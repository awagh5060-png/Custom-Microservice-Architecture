package com.example.Gatekeeper.analyatic_service;

import com.example.Gatekeeper.analyatic_service.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "jwt.secret=" + TestTokens.SECRET,
        "spring.kafka.listener.auto-startup=false",
        "spring.mongodb.uri=${GATEKEEPER_MONGODB_TEST_URI:mongodb://localhost:27017/gatekeeper_analytics_test}" })
@AutoConfigureMockMvc
class SecurityTests {

    private static final String ISSUER = "gatekeeper-api-management";
    private static final String USAGE = "/api/analytics/usage";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/health")).andExpect(status().isOk());
    }

    @Test
    void rejectsMissingToken() throws Exception {
        mockMvc.perform(get(USAGE)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsBadSignature() throws Exception {
        String token = TestTokens.token("another-secret-that-is-also-32-bytes-long", ISSUER, "TENANT_ADMIN", 1L,
                inOneHour());

        mockMvc.perform(withToken(token)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsWrongIssuer() throws Exception {
        String token = TestTokens.token(TestTokens.SECRET, "someone-else", "TENANT_ADMIN", 1L, inOneHour());

        mockMvc.perform(withToken(token)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsExpired() throws Exception {
        String token = TestTokens.token(TestTokens.SECRET, ISSUER, "TENANT_ADMIN", 1L,
                Instant.now().minusSeconds(3600));

        mockMvc.perform(withToken(token)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsOtherRole() throws Exception {
        String token = TestTokens.token(TestTokens.SECRET, ISSUER, "PLATFORM_ADMIN", null, inOneHour());

        mockMvc.perform(withToken(token)).andExpect(status().isForbidden());
    }

    // Without this, a broken role mapping would refuse everyone and the tests above would still pass.
    @Test
    void letsTenantAdminThrough() throws Exception {
        String token = TestTokens.token(TestTokens.SECRET, ISSUER, "TENANT_ADMIN", 1L, inOneHour());

        int status = mockMvc.perform(withToken(token)).andReturn().getResponse().getStatus();

        assertNotEquals(401, status);
        assertNotEquals(403, status);
    }

    @Test
    void rejectsShortSecret() {
        for (String secret : new String[] { "short", "" }) {
            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> new SecurityConfig().jwtDecoder(secret));

            assertTrue(error.getMessage().contains("JWT_SECRET"));
        }
    }

    private static org.springframework.test.web.servlet.RequestBuilder withToken(String token) {
        return get(USAGE).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static Instant inOneHour() {
        return Instant.now().plusSeconds(3600);
    }
}
