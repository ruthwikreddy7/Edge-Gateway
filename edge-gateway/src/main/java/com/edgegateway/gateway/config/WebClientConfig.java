package com.edgegateway.gateway.config;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

/**
 * WebClient Configuration
 */
@Configuration
public class WebClientConfig {

    @Value("${gateway.backend.base-url:http://localhost:8081}")
    private String backendBaseUrl;

    @Value("${gateway.webclient.max-connections:500}")
    private int maxConnections;

    @Value("${gateway.webclient.pending-acquire-timeout-seconds:60}")
    private int pendingAcquireTimeout;

    @Value("${gateway.webclient.max-idle-time-seconds:20}")
    private int maxIdleTime;

    @Value("${gateway.webclient.max-life-time-seconds:60}")
    private int maxLifeTime;

    @Value("${gateway.webclient.connect-timeout-ms:5000}")
    private int connectTimeout;

    @Value("${gateway.webclient.read-timeout-seconds:30}")
    private int readTimeout;

    @Value("${gateway.webclient.write-timeout-seconds:30}")
    private int writeTimeout;

    @Bean
    public ConnectionProvider connectionProvider() {
        return ConnectionProvider.builder("edge-gateway-pool")
                .maxConnections(maxConnections)
                .pendingAcquireTimeout(Duration.ofSeconds(pendingAcquireTimeout))
                .maxIdleTime(Duration.ofSeconds(maxIdleTime))
                .maxLifeTime(Duration.ofSeconds(maxLifeTime))
                .evictInBackground(Duration.ofSeconds(30))
                .metrics(true) // Enable connection pool metrics
                .build();
    }

    /**
     * Creates an HttpClient with timeouts and connection pooling.
     */
    @Bean
    public HttpClient httpClient(ConnectionProvider connectionProvider) {
        return HttpClient.create(connectionProvider)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeout)
                .option(ChannelOption.SO_KEEPALIVE, true)
                .doOnConnected(conn -> conn
                        .addHandlerFirst(new ReadTimeoutHandler(readTimeout, TimeUnit.SECONDS))
                        .addHandlerFirst(new WriteTimeoutHandler(writeTimeout, TimeUnit.SECONDS)))
                .compress(true) // Enable compression
                .responseTimeout(Duration.ofSeconds(readTimeout));
    }

    /**
     * Creates the main WebClient for proxying requests.
     */
    @Bean
    public WebClient webClient(HttpClient httpClient) {
        return WebClient.builder()
                .baseUrl(backendBaseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .codecs(configurer -> {
                    configurer.defaultCodecs().maxInMemorySize(16 * 1024 * 1024);
                })
                .build();
    }
}
