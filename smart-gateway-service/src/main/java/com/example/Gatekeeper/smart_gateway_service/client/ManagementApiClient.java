package com.example.Gatekeeper.smart_gateway_service.client;

import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import com.example.Gatekeeper.smart_gateway_service.dto.LoginRequest;
import com.example.Gatekeeper.smart_gateway_service.dto.LoginResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
public class ManagementApiClient {

    private final RestClient restClient;
    private final String username;
    private final String password;
    private String token;
    private Instant expiresAt;

    public ManagementApiClient(@Value("${management.api.base-url}") String baseUrl,
                               @Value("${management.api.username}") String username,
                               @Value("${management.api.password}") String password) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.username = username;
        this.password = password;
    }

    public synchronized List<GatewayRoute> fetchActiveRoutes() {
        if (token == null || Instant.now().plusSeconds(30).isAfter(expiresAt)) {
            authenticate();
        }
        try {
            return requestRoutes();
        } catch (HttpClientErrorException.Unauthorized exception) {
            authenticate(); // the management service may have restarted with a new signing key
            return requestRoutes();
        }
    }

    private void authenticate() {
        LoginResponse response = restClient.post()
                .uri("/api/auth/login")
                .body(new LoginRequest(username, password))
                .retrieve()
                .body(LoginResponse.class);
        if (response == null || response.token() == null || !"GATEWAY_SERVICE".equals(response.role())) {
            throw new IllegalStateException("API Management did not return a GATEWAY_SERVICE token");
        }
        token = response.token();
        expiresAt = Instant.now().plusSeconds(response.expiresInSeconds());
    }

    private List<GatewayRoute> requestRoutes() {
        return restClient.get()
                .uri("/api/gateway/routes")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(new ParameterizedTypeReference<List<GatewayRoute>>() { });
    }
}
