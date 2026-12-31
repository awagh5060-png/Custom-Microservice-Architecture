package com.example.Gatekeeper.smart_gateway_service.event;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

// Sends on its own thread, because KafkaTemplate.send blocks while the broker is down.
@Component
public class AccessEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AccessEventPublisher.class);

    private final KafkaTemplate<Object, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;
    private final ThreadPoolExecutor executor;

    public AccessEventPublisher(KafkaTemplate<Object, Object> kafkaTemplate, ObjectMapper objectMapper,
                                @Value("${gateway.kafka.access-topic}") String topic,
                                @Value("${gateway.analytics.queue-capacity:10000}") int queueCapacity) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
        this.executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                (task, pool) -> log.warn("Access event queue is full, dropping an event"));
    }

    public void publish(AccessEvent event) {
        executor.execute(() -> send(event));
    }

    private void send(AccessEvent event) {
        try {
            kafkaTemplate.send(topic, event.organizationId().toString(), objectMapper.writeValueAsString(event))
                    .whenComplete((result, exception) -> {
                        if (exception != null) {
                            log.warn("Could not send access event {}", event.eventId(), exception);
                        }
                    });
        } catch (Exception exception) {
            log.warn("Could not send access event {}", event.eventId(), exception);
        }
    }

    // queued events are discarded: draining them with Kafka down would hold up shutdown for hours
    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
