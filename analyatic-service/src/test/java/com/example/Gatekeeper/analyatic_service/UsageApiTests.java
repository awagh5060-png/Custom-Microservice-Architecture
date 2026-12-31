package com.example.Gatekeeper.analyatic_service;

import com.example.Gatekeeper.analyatic_service.model.AccessEvent;
import com.example.Gatekeeper.analyatic_service.repository.AccessEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "jwt.secret=" + TestTokens.SECRET,
        "spring.kafka.listener.auto-startup=false",
        "spring.mongodb.uri=${GATEKEEPER_MONGODB_TEST_URI:mongodb://localhost:27017/gatekeeper_analytics_test}" })
@AutoConfigureMockMvc
class UsageApiTests {

    // MongoDB keeps milliseconds, so the boundaries in these tests must not be finer than that
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessEventRepository repository;

    @BeforeEach
    void emptyCollection() {
        repository.deleteAll();
    }

    @Test
    void totalsPerRoute() throws Exception {
        save(1, "users", 200, 5, hoursAgo(1));
        save(1, "orders", 200, 10, hoursAgo(1));
        save(1, "orders", 399, 20, hoursAgo(1));
        save(1, "orders", 400, 30, hoursAgo(1));
        save(1, "orders", 500, 40, hoursAgo(1));

        usage(request()).andExpect(status().isOk())
                .andExpect(jsonPath("$.routes.length()").value(2))
                .andExpect(jsonPath("$.routes[0].routeId").value("orders"))
                .andExpect(jsonPath("$.routes[0].totalRequests").value(4))
                .andExpect(jsonPath("$.routes[0].errorCount").value(2))
                .andExpect(jsonPath("$.routes[0].averageDurationMs").value(25.0))
                .andExpect(jsonPath("$.routes[1].routeId").value("users"));
    }

    @Test
    void tenantsAreIsolated() throws Exception {
        save(1, "orders", 200, 10, hoursAgo(1));
        save(2, "orders", 500, 90, hoursAgo(1));
        save(2, "orders", 500, 90, hoursAgo(1));

        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
                request(), request().param("organizationId", "2") }) {
            usage(request).andExpect(status().isOk())
                    .andExpect(jsonPath("$.routes.length()").value(1))
                    .andExpect(jsonPath("$.routes[0].totalRequests").value(1))
                    .andExpect(jsonPath("$.routes[0].errorCount").value(0))
                    .andExpect(jsonPath("$.routes[0].averageDurationMs").value(10.0));
        }
    }

    @Test
    void rangeIncludesFromExcludesTo() throws Exception {
        Instant from = hoursAgo(5);
        Instant to = hoursAgo(1);
        save(1, "orders", 200, 10, from);
        save(1, "orders", 200, 10, to);
        save(1, "orders", 200, 10, from.minusSeconds(1));

        usage(request().param("from", from.toString()).param("to", to.toString()))
                .andExpect(jsonPath("$.from").value(from.toString()))
                .andExpect(jsonPath("$.to").value(to.toString()))
                .andExpect(jsonPath("$.routes[0].totalRequests").value(1));
    }

    @Test
    void defaultsToLast24Hours() throws Exception {
        save(1, "orders", 200, 10, hoursAgo(1));
        save(1, "orders", 200, 10, hoursAgo(25));

        String body = usage(request())
                .andExpect(jsonPath("$.routes[0].totalRequests").value(1))
                .andReturn().getResponse().getContentAsString();

        assertEquals(Duration.ofHours(24), Duration.between(field(body, "from"), field(body, "to")));
    }

    @Test
    void oneBoundDefaultsTheOther() throws Exception {
        save(1, "orders", 200, 10, hoursAgo(1));
        save(1, "orders", 200, 10, hoursAgo(30));

        usage(request().param("from", hoursAgo(48).toString()))
                .andExpect(jsonPath("$.routes[0].totalRequests").value(2));
        usage(request().param("to", hoursAgo(24).toString()))
                .andExpect(jsonPath("$.from").value(hoursAgo(48).toString()))
                .andExpect(jsonPath("$.routes[0].totalRequests").value(1));
    }

    @Test
    void emptyRangeListsNoRoutes() throws Exception {
        usage(request()).andExpect(status().isOk())
                .andExpect(jsonPath("$.routes").isArray())
                .andExpect(jsonPath("$.routes").isEmpty());
    }

    @Test
    void rejectsBadRange() throws Exception {
        String time = hoursAgo(1).toString();

        usage(request().param("from", time).param("to", time)).andExpect(status().isBadRequest());
        usage(request().param("from", time).param("to", hoursAgo(2).toString())).andExpect(status().isBadRequest());
        usage(request().param("from", "yesterday")).andExpect(status().isBadRequest());
        // parses as an instant, but is too large for MongoDB to hold
        usage(request().param("to", "+1000000000-01-01T00:00:00Z")).andExpect(status().isBadRequest());
        usage(request().param("from", "-1000000000-01-01T00:00:00Z")).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsTokenWithoutOrganization() throws Exception {
        save(1, "orders", 200, 10, hoursAgo(1));

        usage(get("/api/analytics/usage").header(HttpHeaders.AUTHORIZATION, bearer(null)))
                .andExpect(status().isForbidden());
    }

    private Instant hoursAgo(int hours) {
        return now.minus(hours, ChronoUnit.HOURS);
    }

    private void save(long organizationId, String routeId, int status, long durationMs, Instant occurredAt) {
        repository.save(new AccessEvent(UUID.randomUUID().toString(), organizationId, routeId, "GET", status,
                durationMs, occurredAt));
    }

    // a request from the tenant admin of organization 1
    private static MockHttpServletRequestBuilder request() {
        return get("/api/analytics/usage").header(HttpHeaders.AUTHORIZATION, bearer(1L));
    }

    private ResultActions usage(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request);
    }

    private static String bearer(Long organizationId) {
        return "Bearer " + TestTokens.token(TestTokens.SECRET, "gatekeeper-api-management", "TENANT_ADMIN",
                organizationId, Instant.now().plusSeconds(3600));
    }

    private static Instant field(String body, String name) {
        return Instant.parse(com.jayway.jsonpath.JsonPath.read(body, "$." + name));
    }
}
