package com.example.Gatekeeper.analyatic_service;

import com.example.Gatekeeper.analyatic_service.model.AccessEvent;
import com.example.Gatekeeper.analyatic_service.repository.AccessEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "jwt.secret=" + TestTokens.SECRET,
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.mongodb.uri=${GATEKEEPER_MONGODB_TEST_URI:mongodb://localhost:27017/gatekeeper_analytics_test}" })
@EmbeddedKafka(partitions = 1, topics = "gateway-access-events")
class AccessEventStorageTests {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-31T10:00:00.123Z");

    @Autowired
    private KafkaTemplate<Object, Object> kafkaTemplate;

    @Autowired
    private AccessEventRepository repository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void emptyCollection() {
        repository.deleteAll();
    }

    @Test
    void storesEvent() throws Exception {
        String eventId = UUID.randomUUID().toString();

        send(json(eventId));

        assertEquals(new AccessEvent(eventId, 1L, "orders", "GET", 201, 12L, OCCURRED_AT), awaitStored(eventId));
    }

    @Test
    void duplicateIsStoredOnce() throws Exception {
        String eventId = UUID.randomUUID().toString();

        send(json(eventId));
        send(json(eventId));
        sendMarkerAndAwait();

        assertEquals(2, repository.count());
    }

    @Test
    void skipsInvalidMessages() throws Exception {
        send("not json");
        send("null");
        send("[]");
        send(null);
        send(json("no-status").replace("\"status\":201,", ""));
        send(json("text-status").replace("201", "\"201\""));
        send(json("bad-time").replace(OCCURRED_AT.toString(), "yesterday"));
        send(json("huge-time").replace(OCCURRED_AT.toString(), "+1000000000-01-01T00:00:00Z"));
        sendMarkerAndAwait();

        assertEquals(1, repository.count());
    }

    @Test
    void createsReportIndex() {
        assertTrue(mongoTemplate.indexOps(AccessEvent.class).getIndexInfo().stream()
                .anyMatch(index -> index.getIndexFields().stream().map(IndexField::getKey).toList()
                        .equals(java.util.List.of("organizationId", "occurredAt"))));
    }

    private static String json(String eventId) {
        return ("{\"eventId\":\"%s\",\"organizationId\":1,\"routeId\":\"orders\",\"method\":\"GET\","
                + "\"status\":201,\"durationMs\":12,\"occurredAt\":\"%s\"}").formatted(eventId, OCCURRED_AT);
    }

    private void send(String message) throws Exception {
        kafkaTemplate.send("gateway-access-events", "1", message).get();
    }

    // the topic has one partition, so once the marker is stored everything sent before it has been handled
    private void sendMarkerAndAwait() throws Exception {
        String marker = UUID.randomUUID().toString();
        send(json(marker));
        awaitStored(marker);
    }

    private AccessEvent awaitStored(String eventId) throws InterruptedException {
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (System.nanoTime() < deadline) {
            var stored = repository.findById(eventId);
            if (stored.isPresent()) {
                return stored.get();
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Event " + eventId + " was not stored within 10 seconds");
    }
}
