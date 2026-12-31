package com.example.Gatekeeper.smart_gateway_service.service;

import com.example.Gatekeeper.smart_gateway_service.client.ManagementApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class GatewayConfigurationLoader {

    private static final Logger log = LoggerFactory.getLogger(GatewayConfigurationLoader.class);

    private final ManagementApiClient managementApiClient;
    private final RouteRegistry routeRegistry;

    public GatewayConfigurationLoader(ManagementApiClient managementApiClient, RouteRegistry routeRegistry) {
        this.managementApiClient = managementApiClient;
        this.routeRegistry = routeRegistry;
    }

    // Runs at startup and then periodically, which also covers missed Kafka events.
    // On failure the routes already loaded stay in use.
    @Scheduled(fixedDelayString = "${gateway.configuration.refresh-ms}")
    public synchronized void refresh() {
        try {
            routeRegistry.replaceAll(managementApiClient.fetchActiveRoutes());
        } catch (Exception exception) {
            log.warn("Could not load routes from API Management: {}", exception.getMessage());
        }
    }
}
