package com.edgegateway.gateway.router;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import static org.springframework.web.reactive.function.server.RequestPredicates.GET;
import static org.springframework.web.reactive.function.server.RequestPredicates.path;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

import com.edgegateway.gateway.handler.GatewayProxyHandler;

/**
 * Gateway Router Configuration
 * 
 * Defines routing rules for the gateway using functional endpoints.
 * All /api/** requests are proxied to the backend service.
 */
@Configuration
public class GatewayRouter {

    /**
     * Define gateway routes.
     * 
     * Routes:
     * - /api/** -> Proxy to backend
     * - /health -> Gateway health check
     */
    @Bean
    public RouterFunction<ServerResponse> gatewayRoutes(GatewayProxyHandler proxyHandler) {
        return RouterFunctions
                .route(GET("/health"), request -> 
                        ServerResponse.ok()
                                .contentType(MediaType.APPLICATION_JSON)
                                .bodyValue("{\"status\":\"UP\",\"gateway\":\"edge-velocity\"}"))
                
                .andRoute(path("/api/**"), proxyHandler::proxy);
    }
}
