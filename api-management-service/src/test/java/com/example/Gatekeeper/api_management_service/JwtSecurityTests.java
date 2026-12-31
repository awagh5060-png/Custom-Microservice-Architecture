package com.example.Gatekeeper.api_management_service;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

// Sends real signed tokens through the security filter chain.
@SpringBootTest
@AutoConfigureMockMvc
class JwtSecurityTests {

	private static final String URL = "/api/platform/organizations";
	private static final String ISSUER = "gatekeeper-api-management";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JwtEncoder jwtEncoder;

	private String token(JwtEncoder encoder, String issuer, String role, Instant expiresAt) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(issuer)
				.subject("test-user")
				.issuedAt(expiresAt.minusSeconds(3600))
				.expiresAt(expiresAt)
				.claim("role", role)
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

	private String token(String role) {
		return token(jwtEncoder, ISSUER, role, Instant.now().plusSeconds(3600));
	}

	private void expect(String token, int expected) throws Exception {
		mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().is(expected));
	}

	@Test
	void platformAdminTokenIsAllowed() throws Exception {
		expect(token("PLATFORM_ADMIN"), 200);
	}

	@Test
	void otherRolesAreForbidden() throws Exception {
		expect(token("TENANT_ADMIN"), 403);
		expect(token("GATEWAY_SERVICE"), 403);
	}

	@Test
	void missingTokenIsUnauthorized() throws Exception {
		mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
	}

	@Test
	void badTokensAreUnauthorized() throws Exception {
		Instant later = Instant.now().plusSeconds(3600);
		JwtEncoder otherKey = new NimbusJwtEncoder(new ImmutableSecret<>(
				new SecretKeySpec("another-key-that-is-32-bytes-long".getBytes(), "HmacSHA256")));

		expect("not-a-token", 401);
		expect(token(otherKey, ISSUER, "PLATFORM_ADMIN", later), 401);
		expect(token(jwtEncoder, "someone-else", "PLATFORM_ADMIN", later), 401);
		expect(token(jwtEncoder, ISSUER, "PLATFORM_ADMIN", Instant.now().minusSeconds(600)), 401);
	}
}
