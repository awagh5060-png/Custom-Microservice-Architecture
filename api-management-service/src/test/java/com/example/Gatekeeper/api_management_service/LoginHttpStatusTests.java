package com.example.Gatekeeper.api_management_service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

// A real server is needed: MockMvc does not perform the /error dispatch.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginHttpStatusTests {

	@LocalServerPort
	private int port;

	private int login(String body) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
		}
	}

	@Test
	void badCredentialsReturn401() throws Exception {
		assertEquals(401, login("{\"username\":\"no-such-user\",\"password\":\"x\"}"));
	}

	@Test
	void blankFieldsReturn400() throws Exception {
		assertEquals(400, login("{\"username\":\"\",\"password\":\"\"}"));
	}

	@Test
	void malformedJsonReturns400() throws Exception {
		assertEquals(400, login("{"));
	}
}
