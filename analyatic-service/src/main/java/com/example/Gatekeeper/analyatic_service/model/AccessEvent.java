package com.example.Gatekeeper.analyatic_service.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

// The event ID is the document ID, so a repeated message is saved once.
@Document("access_events")
@CompoundIndex(def = "{'organizationId': 1, 'occurredAt': 1}")
public record AccessEvent(@Id String eventId, Long organizationId, String routeId, String method, int status,
                          long durationMs, Instant occurredAt) {
}
