package com.example.Gatekeeper.analyatic_service.event;

import com.example.Gatekeeper.analyatic_service.model.AccessEvent;
import com.example.Gatekeeper.analyatic_service.repository.AccessEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.format.DateTimeParseException;

@Component
public class AccessEventListener {

    private static final Logger log = LoggerFactory.getLogger(AccessEventListener.class);

    private final AccessEventRepository repository;
    private final ObjectMapper objectMapper;

    public AccessEventListener(AccessEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    // An invalid message is skipped, because retrying cannot fix it. A failed save is thrown, so it is retried.
    @KafkaListener(topics = "${analytics.kafka.access-topic}", groupId = "analytics-access-events")
    public void onMessage(@Payload(required = false) String message) {
        AccessEvent event = parse(message);
        if (event == null) {
            log.warn("Skipping an invalid access event: {}", message);
            return;
        }
        repository.save(event);
    }

    private AccessEvent parse(String message) {
        // a record with no value arrives as null
        if (message == null) {
            return null;
        }
        try {
            JsonNode json = objectMapper.readTree(message);
            JsonNode eventId = json.path("eventId");
            JsonNode organizationId = json.path("organizationId");
            JsonNode routeId = json.path("routeId");
            JsonNode method = json.path("method");
            JsonNode status = json.path("status");
            JsonNode durationMs = json.path("durationMs");
            JsonNode occurredAt = json.path("occurredAt");
            if (!eventId.isString() || !isLong(organizationId) || !routeId.isString() || !method.isString()
                    || !status.isIntegralNumber() || !status.canConvertToInt() || !isLong(durationMs)
                    || !occurredAt.isString()) {
                return null;
            }
            Instant time = Instant.parse(occurredAt.stringValue());
            // MongoDB holds dates as milliseconds. Failing here skips the message instead of retrying it forever.
            time.toEpochMilli();
            return new AccessEvent(eventId.stringValue(), organizationId.longValue(), routeId.stringValue(),
                    method.stringValue(), status.intValue(), durationMs.longValue(),
                    time);
        } catch (JacksonException | DateTimeParseException | ArithmeticException exception) {
            return null;
        }
    }

    private static boolean isLong(JsonNode node) {
        return node.isIntegralNumber() && node.canConvertToLong();
    }
}
