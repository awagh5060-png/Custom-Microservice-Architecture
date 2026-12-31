package com.example.Gatekeeper.analyatic_service;

import com.example.Gatekeeper.analyatic_service.repository.AccessEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "jwt.secret=" + TestTokens.SECRET,
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.mongodb.uri=${GATEKEEPER_MONGODB_TEST_URI:mongodb://localhost:27017/gatekeeper_analytics_test}",
        "analytics.kafka.retry-interval-ms=50" })
@EmbeddedKafka(partitions = 1, topics = "gateway-access-events")
class AccessEventRetryTests {

    @Autowired
    private KafkaTemplate<Object, Object> kafkaTemplate;

    @MockitoBean
    private AccessEventRepository repository;

    // 15 failures is past Spring Kafka's default of 10 attempts
    @Test
    void retriesUntilTheEventIsSaved() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        when(repository.save(any())).thenAnswer(invocation -> {
            if (attempts.incrementAndGet() <= 15) {
                throw new DataAccessResourceFailureException("MongoDB is down");
            }
            return invocation.getArgument(0);
        });

        kafkaTemplate.send("gateway-access-events", "1", "{\"eventId\":\"retried\",\"organizationId\":1,"
                + "\"routeId\":\"orders\",\"method\":\"GET\",\"status\":200,\"durationMs\":5,"
                + "\"occurredAt\":\"2026-12-31T10:00:00Z\"}").get();

        verify(repository, timeout(15000).times(16)).save(any());
    }
}
