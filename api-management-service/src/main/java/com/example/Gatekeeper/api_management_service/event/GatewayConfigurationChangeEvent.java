package com.example.Gatekeeper.api_management_service.event;

import java.time.LocalDateTime;
import java.util.UUID;

public record GatewayConfigurationChangeEvent(String eventId, String changeType, Long organizationId,
                                              String routeId, Long configurationVersion,
                                              LocalDateTime occurredAt) {

    public static GatewayConfigurationChangeEvent of(String changeType, Long organizationId,
                                                     String routeId, Long configurationVersion) {
        return new GatewayConfigurationChangeEvent(UUID.randomUUID().toString(), changeType,
                organizationId, routeId, configurationVersion, LocalDateTime.now());
    }
}
