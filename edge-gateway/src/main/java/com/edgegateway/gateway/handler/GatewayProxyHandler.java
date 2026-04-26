package com.edgegateway.gateway.handler;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;

import com.edgegateway.gateway.cache.CacheService;
import com.edgegateway.gateway.metrics.GatewayMetrics;
import com.edgegateway.gateway.ratelimit.RateLimitService;

import reactor.core.publisher.Mono;

/**
 * Gateway Proxy Handler
 * 
 * The core proxy engine that handles all incoming requests.
 * Implements the "Happy Path" data flow:
 * 1. Rate Limit Check
 * 2. Cache Check (GET only)
 * 3. Forward to Backend
 * 4. Cache Response (GET only)
 * 5. Stream Response to Client
 */
@Component
public class GatewayProxyHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayProxyHandler.class);

    private static final Set<String> EXCLUDED_REQUEST_HEADERS = Set.of(
            "host",
            "transfer-encoding",
            "connection",
            "upgrade",
            "proxy-connection",
            "keep-alive"
    );

    private static final Set<String> EXCLUDED_RESPONSE_HEADERS = Set.of(
            "transfer-encoding",
            "connection"
    );

    private final WebClient webClient;
    private final RateLimitService rateLimitService;
    private final CacheService cacheService;
    private final GatewayMetrics metrics;

    public GatewayProxyHandler(
            WebClient webClient,
            RateLimitService rateLimitService,
            CacheService cacheService,
            GatewayMetrics metrics) {
        this.webClient = webClient;
        this.rateLimitService = rateLimitService;
        this.cacheService = cacheService;
        this.metrics = metrics;
    }

    public Mono<ServerResponse> proxy(ServerRequest request) {
        long startTime = System.nanoTime();
        String clientIp = extractClientIp(request);
        String path = request.path();
        String queryString = request.uri().getRawQuery();
        HttpMethod method = request.method();

        log.debug("Incoming request: {} {} from {}", method, path, clientIp);

        return rateLimitService.tryAcquire(clientIp)
                .flatMap(allowed -> {
                    if (!allowed) {
                        log.debug("Rate limited: {}", clientIp);
                        metrics.recordRateLimitRejection();
                        return buildRateLimitResponse(clientIp);
                    }

                    if (method == HttpMethod.GET) {
                        String cacheKey = buildCacheKey(path, queryString);
                        return cacheService.get(cacheKey)
                                .flatMap(cachedResponse -> {
                                    log.debug("Cache hit for: {}", cacheKey);
                                    metrics.recordCacheHit(startTime);
                                    return buildCachedResponse(cachedResponse);
                                })
                                .switchIfEmpty(
                                    forwardToBackend(request, startTime, path, queryString, true)
                                );
                    } else {
                        return forwardToBackend(request, startTime, path, queryString, false);
                    }
                });
    }

    /**
     * Forward request to backend service.
     * 
     * @param request Original request
     * @param startTime Request start time for metrics
     * @param path Request path
     * @param queryString Query parameters
     * @param cacheResponse Whether to cache the response (GET only)
     */
    private Mono<ServerResponse> forwardToBackend(
            ServerRequest request, 
            long startTime, 
            String path,
            String queryString,
            boolean cacheResponse) {
        
        HttpMethod method = request.method();
        
        String upstreamPath = path + (queryString != null ? "?" + queryString : "");
        
        log.debug("Forwarding to backend: {} {}", method, upstreamPath);
        
        WebClient.RequestBodySpec requestSpec = webClient
                .method(method)
                .uri(upstreamPath);

        request.headers().asHttpHeaders().forEach((name, values) -> {
            if (!EXCLUDED_REQUEST_HEADERS.contains(name.toLowerCase())) {
                requestSpec.header(name, values.toArray(new String[0]));
            }
        });

        Mono<WebClient.ResponseSpec> responseSpecMono;
        if (method == HttpMethod.POST || method == HttpMethod.PUT || method == HttpMethod.PATCH) {
            responseSpecMono = request.bodyToMono(byte[].class)
                    .defaultIfEmpty(new byte[0])
                    .map(body -> requestSpec.body(BodyInserters.fromValue(body)).retrieve());
        } else {
            responseSpecMono = Mono.just(requestSpec.retrieve());
        }

        return responseSpecMono
                .flatMap(responseSpec -> responseSpec
                        .toEntity(byte[].class)
                        .flatMap(responseEntity -> {
                            HttpStatus status = (HttpStatus) responseEntity.getStatusCode();
                            byte[] body = responseEntity.getBody();
                            HttpHeaders headers = responseEntity.getHeaders();
                            
                            metrics.recordUpstreamRequest(startTime, status.value());
                            
                            Mono<Void> cacheMono = Mono.empty();
                            if (cacheResponse && status.is2xxSuccessful() && body != null) {
                                String cacheKey = buildCacheKey(path, queryString);
                                String contentType = headers.getFirst(HttpHeaders.CONTENT_TYPE);
                                cacheMono = cacheService.put(cacheKey, body, contentType);
                            }
                            
                            return cacheMono.then(buildProxiedResponse(status, headers, body));
                        }))
                .onErrorResume(WebClientResponseException.class, ex -> {
                    log.warn("Backend error: {} {}", ex.getStatusCode(), ex.getMessage());
                    metrics.recordUpstreamRequest(startTime, ex.getStatusCode().value());
                    return buildErrorResponse(ex);
                })
                .onErrorResume(Exception.class, ex -> {
                    log.error("Proxy error: {}", ex.getMessage(), ex);
                    metrics.recordUpstreamRequest(startTime, 502);
                    return buildGatewayErrorResponse(ex);
                });
    }

    /**
     * Build response from proxied backend response.
     */
    private Mono<ServerResponse> buildProxiedResponse(HttpStatus status, HttpHeaders headers, byte[] body) {
        ServerResponse.BodyBuilder responseBuilder = ServerResponse.status(status);
        
        headers.forEach((name, values) -> {
            if (!EXCLUDED_RESPONSE_HEADERS.contains(name.toLowerCase())) {
                responseBuilder.header(name, values.toArray(new String[0]));
            }
        });
        
        responseBuilder.header("X-Gateway", "edge-velocity");
        responseBuilder.header("X-Cache", "MISS");
        
        if (body != null && body.length > 0) {
            return responseBuilder.bodyValue(body);
        } else {
            return responseBuilder.build();
        }
    }

    /**
     * Build response from cached data.
     */
    private Mono<ServerResponse> buildCachedResponse(CacheService.CachedResponse cached) {
        ServerResponse.BodyBuilder builder = ServerResponse.ok()
                .header("X-Gateway", "edge-velocity")
                .header("X-Cache", "HIT");
        
        if (cached.contentType() != null) {
            builder.contentType(MediaType.parseMediaType(cached.contentType()));
        }
        
        return builder.bodyValue(cached.body());
    }

    /**
     * Build 429 Too Many Requests response.
     */
    private Mono<ServerResponse> buildRateLimitResponse(String clientIp) {
        int retryAfter = (int) (1.0 / rateLimitService.getRefillRate());
        return ServerResponse.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("X-RateLimit-Retry-After", String.valueOf(retryAfter))
                .header("Retry-After", String.valueOf(retryAfter))
                .header("X-Gateway", "edge-velocity")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"error\":\"Rate limit exceeded\",\"retryAfter\":" + retryAfter + "}");
    }

    /**
     * Build error response from WebClient exception.
     */
    private Mono<ServerResponse> buildErrorResponse(WebClientResponseException ex) {
        return ServerResponse
                .status(ex.getStatusCode())
                .header("X-Gateway", "edge-velocity")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(ex.getResponseBodyAsString());
    }

    /**
     * Build 502 Bad Gateway response.
     */
    private Mono<ServerResponse> buildGatewayErrorResponse(Exception ex) {
        return ServerResponse.status(HttpStatus.BAD_GATEWAY)
                .header("X-Gateway", "edge-velocity")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"error\":\"Bad Gateway\",\"message\":\"" + 
                           ex.getMessage().replace("\"", "'") + "\"}");
    }

    /**
     * Build cache key from path and query string.
     * Format: ${path}-${queryString}
     */
    private String buildCacheKey(String path, String queryString) {
        if (queryString != null && !queryString.isEmpty()) {
            return path + "-" + queryString;
        }
        return path;
    }

    /**
     * Extract client IP address.
     * Checks X-Forwarded-For header first (for proxied requests).
     */
    private String extractClientIp(ServerRequest request) {
        String xForwardedFor = request.headers().firstHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        
        ServerHttpRequest httpRequest = request.exchange().getRequest();
        if (httpRequest.getRemoteAddress() != null) {
            return httpRequest.getRemoteAddress().getAddress().getHostAddress();
        }
        
        return "unknown";
    }
}
