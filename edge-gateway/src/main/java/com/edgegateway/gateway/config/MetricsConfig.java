package com.edgegateway.gateway.config;

import com.edgegateway.gateway.metrics.GatewayMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.actuate.autoconfigure.metrics.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metrics Configuration
 * 
 * Configures Micrometer metrics and Prometheus integration.
 */
@Configuration
public class MetricsConfig {

    /**
     * Customize meter registry with common tags.
     */
    @Bean
    public MeterRegistryCustomizer<MeterRegistry> metricsCommonTags() {
        return registry -> registry.config()
                .commonTags("application", "edge-gateway");
    }

    /**
     * Register custom gateway metrics.
     */
    @Bean
    public MeterRegistryCustomizer<MeterRegistry> gatewayMetricsBinder(GatewayMetrics gatewayMetrics) {
        return gatewayMetrics::bindTo;
    }
}
