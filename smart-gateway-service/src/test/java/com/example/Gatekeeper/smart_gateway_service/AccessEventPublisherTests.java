package com.example.Gatekeeper.smart_gateway_service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;

import com.example.Gatekeeper.smart_gateway_service.event.AccessEvent;
import com.example.Gatekeeper.smart_gateway_service.event.AccessEventPublisher;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class AccessEventPublisherTests {

	@SuppressWarnings("unchecked")
	private final KafkaTemplate<Object, Object> kafka = mock(KafkaTemplate.class);
	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final CountDownLatch brokerBack = new CountDownLatch(1);
	private final AccessEvent event = new AccessEvent("e1", 1L, "orders", "GET", 200, 12,
			Instant.parse("2026-12-31T10:00:00Z"));
	private AccessEventPublisher publisher;

	@AfterEach
	void stop() {
		brokerBack.countDown();
		publisher.shutdown();
	}

	private AccessEventPublisher publisher(int queueCapacity) {
		publisher = new AccessEventPublisher(kafka, objectMapper, "t", queueCapacity);
		return publisher;
	}

	private void blockSend() {
		when(kafka.send(any(), any(), any())).thenAnswer(invocation -> {
			brokerBack.await(5, TimeUnit.SECONDS);
			return CompletableFuture.completedFuture(null);
		});
	}

	@Test
	void sendsJsonKeyedByOrganization() {
		publisher(10).publish(event);

		ArgumentCaptor<Object> value = ArgumentCaptor.forClass(Object.class);
		verify(kafka, timeout(1000)).send(eq("t"), eq("1"), value.capture());
		JsonNode json = objectMapper.readTree((String) value.getValue());
		assertEquals(Set.of("eventId", "organizationId", "routeId", "method", "status", "durationMs", "occurredAt"),
				json.propertyNames().stream().collect(Collectors.toSet()));
		assertEquals("2026-12-31T10:00:00Z", json.get("occurredAt").asString());
	}

	@Test
	void publishReturnsWhileKafkaBlocks() {
		blockSend();
		publisher(10);

		assertTimeout(Duration.ofMillis(200), () -> publisher.publish(event));
	}

	@Test
	void sendFailureIsSwallowed() {
		when(kafka.send(any(), any(), any())).thenThrow(new IllegalStateException("broker down"))
				.thenReturn(CompletableFuture.completedFuture(null));
		publisher(10);

		publisher.publish(event);
		publisher.publish(event);

		verify(kafka, timeout(1000).times(2)).send(any(), any(), any());
	}

	@Test
	void dropsWhenQueueIsFull() {
		blockSend();
		publisher(1);

		for (int i = 0; i < 5; i++) {
			publisher.publish(event);
		}
		brokerBack.countDown();

		verify(kafka, after(500).atMost(2)).send(any(), any(), any());
	}
}
