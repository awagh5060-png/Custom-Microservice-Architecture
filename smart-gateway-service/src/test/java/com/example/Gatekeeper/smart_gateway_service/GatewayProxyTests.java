package com.example.Gatekeeper.smart_gateway_service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.Gatekeeper.smart_gateway_service.client.ManagementApiClient;
import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import com.example.Gatekeeper.smart_gateway_service.dto.HeaderRule;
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
}
