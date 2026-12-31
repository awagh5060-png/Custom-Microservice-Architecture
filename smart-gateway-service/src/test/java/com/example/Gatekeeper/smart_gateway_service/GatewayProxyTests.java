package com.example.Gatekeeper.smart_gateway_service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.Gatekeeper.smart_gateway_service.client.ManagementApiClient;
import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import com.example.Gatekeeper.smart_gateway_service.dto.HeaderRule;
import com.example.Gatekeeper.smart_gateway_service.event.AccessEvent;
import com.example.Gatekeeper.smart_gateway_service.event.AccessEventPublisher;
import com.example.Gatekeeper.smart_gateway_service.service.RouteRegistry;
import com.sun.net.httpserver.HttpServer;

// A real HTTP server stands in for the target; Redis and API Management are mocked.
@SpringBootTest(properties = { "gateway.configuration.refresh-ms=3600000", "spring.kafka.listener.auto-startup=false" })
@AutoConfigureMockMvc
class GatewayProxyTests {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private RouteRegistry routeRegistry;
	@MockitoBean
	private ManagementApiClient managementApiClient;
	@MockitoBean
	private StringRedisTemplate redisTemplate;
	@MockitoBean
	private AccessEventPublisher accessEventPublisher;

	private HttpServer target;
	private final AtomicInteger calls = new AtomicInteger();
	private final Map<String, String> redis = new HashMap<>();

	@BeforeEach
	@SuppressWarnings("unchecked")
	void start() throws IOException {
		ValueOperations<String, String> values = org.mockito.Mockito.mock(ValueOperations.class);
		when(redisTemplate.opsForValue()).thenReturn(values);
		when(values.setIfAbsent(anyString(), anyString(), any(java.time.Duration.class)))
				.thenAnswer(i -> redis.putIfAbsent(i.getArgument(0), i.getArgument(1)) == null);
		when(values.get(anyString())).thenAnswer(i -> redis.get(i.<String>getArgument(0)));
		org.mockito.Mockito.doAnswer(i -> redis.put(i.getArgument(0), i.getArgument(1)))
				.when(values).set(anyString(), anyString(), any(java.time.Duration.class));

		// echoes what it received
		target = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		target.createContext("/", exchange -> {
			calls.incrementAndGet();
			String uri = exchange.getRequestURI().toString();
			if (uri.contains("slow")) {
				try {
					Thread.sleep(800);
				} catch (InterruptedException ignored) {
					Thread.currentThread().interrupt();
				}
			}
			byte[] body = (exchange.getRequestMethod() + " " + uri + " "
					+ exchange.getRequestHeaders().getFirst("X-Tenant") + " "
					+ new String(exchange.getRequestBody().readAllBytes())).getBytes();
			exchange.getResponseHeaders().add("X-Internal", "secret");
			exchange.sendResponseHeaders(201, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		target.start();
		routeRegistry.replaceAll(List.of(route("open", "/acme/orders/**", false, null)));
	}

	@AfterEach
	void stop() {
		target.stop(0);
	}

	private GatewayRoute route(String id, String pattern, boolean idempotent, Integer limit) {
		GatewayRoute route = new GatewayRoute();
		route.setOrganizationId(1L);
		route.setRouteId(id);
		route.setPathPattern(pattern);
		route.setTargetBaseUrl("http://127.0.0.1:" + target.getAddress().getPort());
		route.setTargetPathPrefix("/internal/");
		route.setResponseTimeoutMs(300);
		route.setIdempotencyEnabled(idempotent);
		route.setRequestsPerMinute(limit);
		route.setAllowedMethods(Set.of("GET", "POST", "PUT"));
		route.setHeaderRules(List.of(new HeaderRule("REQUEST", "ADD", "X-Tenant", "acme"),
				new HeaderRule("RESPONSE", "REMOVE", "X-Internal", null)));
		return route;
	}

	@Test
	void forwardsPathQueryBodyAndAppliesHeaderRules() throws Exception {
		mockMvc.perform(get(java.net.URI.create("/acme/orders/7/items?a=b%20c")).header("X-Tenant", "spoofed"))
				.andExpect(status().isCreated())
				.andExpect(content().string("GET /internal/7/items?a=b%20c acme "))
				.andExpect(header().doesNotExist("X-Internal"))
				.andExpect(header().exists("X-Correlation-ID"));

		mockMvc.perform(put("/acme/orders").contentType("application/x-www-form-urlencoded").content("x=1"))
				.andExpect(content().string("PUT /internal acme x=1"));
	}

	@Test
	void unknownRouteAndMethod() throws Exception {
		mockMvc.perform(get("/nobody/orders")).andExpect(status().isNotFound());
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/acme/orders/1"))
				.andExpect(status().isMethodNotAllowed()).andExpect(header().exists("Allow"));
		assertEquals(0, calls.get());
	}

	@Test
	void slowTargetReturns504() throws Exception {
		mockMvc.perform(get("/acme/orders/slow")).andExpect(status().isGatewayTimeout());
	}

	@Test
	void rateLimit() throws Exception {
		routeRegistry.replaceAll(List.of(route("limited", "/acme/limited", false, 1)));
		when(redisTemplate.execute(any(RedisScript.class), any(List.class), eq("60")))
				.thenReturn("1:60", "2:42");

		mockMvc.perform(get("/acme/limited")).andExpect(status().isCreated())
				.andExpect(header().string("X-RateLimit-Remaining", "0"));
		mockMvc.perform(get("/acme/limited")).andExpect(status().isTooManyRequests())
				.andExpect(header().string("Retry-After", "42"));
		assertEquals(1, calls.get());
	}

	@Test
	void idempotentPostReachesTargetOnce() throws Exception {
		routeRegistry.replaceAll(List.of(route("pay", "/acme/pay", true, null)));

		mockMvc.perform(post("/acme/pay").content("10")).andExpect(status().isBadRequest());
		mockMvc.perform(post("/acme/pay").header("Idempotency-Key", "k1").content("10"))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/acme/pay").header("Idempotency-Key", "k1").content("10"))
				.andExpect(status().isCreated())
				.andExpect(content().string("POST /internal acme 10"))
				.andExpect(header().string("Idempotent-Replayed", "true"));
		mockMvc.perform(post("/acme/pay").header("Idempotency-Key", "k1").content("99"))
				.andExpect(status().is(422));
		assertEquals(1, calls.get());
	}

	// every request on a matched route must produce exactly one event
	private List<AccessEvent> events(int requests) {
		ArgumentCaptor<AccessEvent> captor = ArgumentCaptor.forClass(AccessEvent.class);
		verify(accessEventPublisher, times(requests)).publish(captor.capture());
		return captor.getAllValues();
	}

	private List<Integer> statuses(int requests) {
		return events(requests).stream().map(AccessEvent::status).toList();
	}

	@Test
	void recordsSuccessfulRequest() throws Exception {
		mockMvc.perform(get("/acme/orders/1")).andExpect(status().isCreated());

		AccessEvent event = events(1).get(0);
		assertEquals(201, event.status());
		assertEquals(1L, event.organizationId());
		assertEquals("open", event.routeId());
		assertEquals("GET", event.method());
		assertTrue(event.durationMs() >= 0);
		assertTrue(!event.eventId().isBlank());
	}

	@Test
	void eventIdIgnoresCorrelationId() throws Exception {
		mockMvc.perform(get("/acme/orders/1").header("X-Correlation-ID", "same"));
		mockMvc.perform(get("/acme/orders/1").header("X-Correlation-ID", "same"));

		List<AccessEvent> events = events(2);
		assertNotEquals(events.get(0).eventId(), events.get(1).eventId());
	}

	@Test
	void recordsMethodNotAllowed() throws Exception {
		mockMvc.perform(delete("/acme/orders/1"));

		assertEquals(List.of(405), statuses(1));
	}

	@Test
	void recordsTimeout() throws Exception {
		mockMvc.perform(get("/acme/orders/slow"));

		assertEquals(List.of(504), statuses(1));
	}

	@Test
	void recordsConnectFailure() throws Exception {
		GatewayRoute unreachable = route("down", "/acme/down", false, null);
		unreachable.setTargetBaseUrl("http://127.0.0.1:1");
		// Windows takes about two seconds to refuse a connection
		unreachable.setResponseTimeoutMs(10000);
		routeRegistry.replaceAll(List.of(unreachable));

		mockMvc.perform(get("/acme/down"));

		assertEquals(List.of(502), statuses(1));
	}

	@Test
	void recordsRateLimitAndRedisFailure() throws Exception {
		routeRegistry.replaceAll(List.of(route("limited", "/acme/limited", false, 1)));
		when(redisTemplate.execute(any(RedisScript.class), any(List.class), eq("60")))
				.thenReturn("2:42")
				.thenThrow(new RedisConnectionFailureException("down"));

		mockMvc.perform(get("/acme/limited"));
		mockMvc.perform(get("/acme/limited"));

		assertEquals(List.of(429, 503), statuses(2));
	}

	@Test
	void recordsIdempotencyOutcomes() throws Exception {
		routeRegistry.replaceAll(List.of(route("pay", "/acme/pay", true, null)));

		mockMvc.perform(post("/acme/pay").content("10"));
		mockMvc.perform(post("/acme/pay").header("Idempotency-Key", "k1").content("10"));
		mockMvc.perform(post("/acme/pay").header("Idempotency-Key", "k1").content("10"));
		mockMvc.perform(post("/acme/pay").header("Idempotency-Key", "k1").content("99"));

		assertEquals(List.of(400, 201, 201, 422), statuses(4));
	}

	@Test
	void recordsIdempotencyConflict() throws Exception {
		routeRegistry.replaceAll(List.of(route("pay", "/acme/pay/**", true, null)));

		mockMvc.perform(post("/acme/pay/slow").header("Idempotency-Key", "k1").content("10"));
		mockMvc.perform(post("/acme/pay/slow").header("Idempotency-Key", "k1").content("10"));

		assertEquals(List.of(504, 409), statuses(2));
	}

	@Test
	void recordsTooLargeBody() throws Exception {
		mockMvc.perform(post("/acme/orders").content(new byte[10 * 1024 * 1024 + 1]));

		assertEquals(List.of(413), statuses(1));
	}

	@Test
	void recordsUnexpectedError() {
		GatewayRoute broken = route("broken", "/acme/broken", false, null);
		broken.setAllowedMethods(null);
		routeRegistry.replaceAll(List.of(broken));

		assertThrows(Exception.class, () -> mockMvc.perform(get("/acme/broken")));

		assertEquals(List.of(500), statuses(1));
	}

	@Test
	void noEventForUnknownRoute() throws Exception {
		mockMvc.perform(get("/nobody/x")).andExpect(status().isNotFound());

		verifyNoInteractions(accessEventPublisher);
	}
}
