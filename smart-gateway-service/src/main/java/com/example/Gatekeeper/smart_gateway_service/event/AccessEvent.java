package com.example.Gatekeeper.smart_gateway_service.event;

import java.time.Instant;

// One request on a matched route. Carries no body, headers, path or client address.
public record AccessEvent(String eventId, Long organizationId, String routeId, String method, int status,
                          long durationMs, Instant occurredAt) {
}
