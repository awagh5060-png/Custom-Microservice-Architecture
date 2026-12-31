package com.example.Gatekeeper.smart_gateway_service.service;

import com.example.Gatekeeper.smart_gateway_service.dto.GatewayErrorResponse;
import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import com.example.Gatekeeper.smart_gateway_service.dto.HeaderRule;
import com.example.Gatekeeper.smart_gateway_service.event.AccessEvent;
import com.example.Gatekeeper.smart_gateway_service.event.AccessEventPublisher;
import com.example.Gatekeeper.smart_gateway_service.exception.GatewayPolicyException;
import com.example.Gatekeeper.smart_gateway_service.model.CompiledRoute;
import com.example.Gatekeeper.smart_gateway_service.model.RateLimitResult;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class GatewayService {

    private static final Logger log = LoggerFactory.getLogger(GatewayService.class);
    private static final int MAX_BODY_BYTES = 10 * 1024 * 1024;
    private static final String CORRELATION_ID = "X-Correlation-ID";
    // headers that belong to one connection, or that the HTTP client sets itself
    private static final Set<String> HOP_BY_HOP = Set.of("connection", "keep-alive", "proxy-authenticate",
            "proxy-authorization", "te", "trailer", "transfer-encoding", "upgrade", "host", "content-length",
            "expect");

    private final RouteRegistry routeRegistry;
    private final ObjectMapper objectMapper;
    private final RateLimitService rateLimitService;
    private final IdempotencyService idempotencyService;
    private final ProxyClient proxyClient;
    private final AccessEventPublisher accessEventPublisher;

    public GatewayService(RouteRegistry routeRegistry, ObjectMapper objectMapper,
                          RateLimitService rateLimitService, IdempotencyService idempotencyService,
                          ProxyClient proxyClient, AccessEventPublisher accessEventPublisher) {
        this.routeRegistry = routeRegistry;
        this.objectMapper = objectMapper;
        this.rateLimitService = rateLimitService;
        this.idempotencyService = idempotencyService;
        this.proxyClient = proxyClient;
        this.accessEventPublisher = accessEventPublisher;
    }

    public ResponseEntity<byte[]> handle(HttpServletRequest request) {
        Instant occurredAt = Instant.now();
        long start = System.nanoTime();
        String correlationId = correlationId(request);
        Optional<CompiledRoute> match = routeRegistry.find(request.getRequestURI());
        if (match.isEmpty()) {
            // belongs to no organization, so there is nothing to record
            return error(HttpStatus.NOT_FOUND, "No active route matches this request", correlationId,
                    new HttpHeaders());
        }

        GatewayRoute route = match.get().route();
        // stays 500 if handling throws
        int status = HttpStatus.INTERNAL_SERVER_ERROR.value();
        try {
            ResponseEntity<byte[]> response = handleRoute(request, match.get(), correlationId);
            status = response.getStatusCode().value();
            return response;
        } finally {
            accessEventPublisher.publish(new AccessEvent(UUID.randomUUID().toString(), route.getOrganizationId(),
                    route.getRouteId(), request.getMethod(), status,
                    Duration.ofNanos(System.nanoTime() - start).toMillis(), occurredAt));
        }
    }

    private ResponseEntity<byte[]> handleRoute(HttpServletRequest request, CompiledRoute match,
                                               String correlationId) {
        GatewayRoute route = match.route();
        HttpHeaders policyHeaders = new HttpHeaders();
        try {
            if (!route.getAllowedMethods().contains(request.getMethod())) {
                policyHeaders.set(HttpHeaders.ALLOW, String.join(", ", route.getAllowedMethods()));
                throw new GatewayPolicyException(HttpStatus.METHOD_NOT_ALLOWED,
                        "HTTP method is not allowed for this route");
            }

            RateLimitResult rateLimit = rateLimitService.check(route, request.getRemoteAddr());
            if (rateLimit.limit() > 0) {
                policyHeaders.set("X-RateLimit-Limit", String.valueOf(rateLimit.limit()));
                policyHeaders.set("X-RateLimit-Remaining", String.valueOf(rateLimit.remaining()));
            }
            if (!rateLimit.allowed()) {
                policyHeaders.set(HttpHeaders.RETRY_AFTER, String.valueOf(rateLimit.retryAfterSeconds()));
                throw new GatewayPolicyException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
            }

            byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                throw new GatewayPolicyException(HttpStatus.CONTENT_TOO_LARGE, "Request body is too large");
            }
            return forward(request, match, body, correlationId, policyHeaders);
        } catch (GatewayPolicyException exception) {
            return error(exception.getStatus(), exception.getMessage(), correlationId, policyHeaders);
        } catch (IOException exception) {
            return error(HttpStatus.BAD_REQUEST, "Could not read the request", correlationId, policyHeaders);
        }
    }

    private ResponseEntity<byte[]> forward(HttpServletRequest request, CompiledRoute match, byte[] body,
                                           String correlationId, HttpHeaders policyHeaders) {
        GatewayRoute route = match.route();
        String idempotencyKey = null;
        String fingerprint = null;

        if (route.isIdempotencyEnabled() && "POST".equals(request.getMethod())) {
            String header = request.getHeader("Idempotency-Key");
            if (header == null || header.isBlank() || header.length() > 200) {
                throw new GatewayPolicyException(HttpStatus.BAD_REQUEST,
                        "This route requires an Idempotency-Key header of at most 200 characters");
            }
            idempotencyKey = idempotencyService.key(route, header);
            fingerprint = fingerprint(request, body);
            Optional<IdempotencyService.Entry> stored = idempotencyService.begin(idempotencyKey, fingerprint);
            if (stored.isPresent()) {
                HttpHeaders headers = new HttpHeaders();
                stored.get().headers().forEach(headers::addAll);
                headers.set("Idempotent-Replayed", "true");
                return respond(stored.get().status(), headers, stored.get().body(), correlationId, policyHeaders);
            }
        }

        try {
            HttpResponse<byte[]> response = proxyClient.send(request.getMethod(), targetUri(request, match),
                    requestHeaders(request, route, correlationId), body,
                    Duration.ofMillis(route.getResponseTimeoutMs()));
            HttpHeaders headers = responseHeaders(response, route);
            if (idempotencyKey != null) {
                Map<String, List<String>> copy = new LinkedHashMap<>();
                headers.forEach(copy::put);
                idempotencyService.complete(idempotencyKey,
                        new IdempotencyService.Entry(fingerprint, response.statusCode(), copy, response.body()));
            }
            return respond(response.statusCode(), headers, response.body(), correlationId, policyHeaders);
        } catch (ConnectException | HttpConnectTimeoutException exception) {
            if (idempotencyKey != null) {
                idempotencyService.release(idempotencyKey);
            }
            return error(HttpStatus.BAD_GATEWAY, "Could not connect to the target service",
                    correlationId, policyHeaders);
        } catch (HttpTimeoutException exception) {
            return error(HttpStatus.GATEWAY_TIMEOUT, "The target service did not respond in time",
                    correlationId, policyHeaders);
        } catch (IOException | IllegalArgumentException exception) {
            log.warn("Request {} to route {} failed", correlationId, route.getRouteId(), exception);
            return error(HttpStatus.BAD_GATEWAY, "The request to the target service failed",
                    correlationId, policyHeaders);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return error(HttpStatus.SERVICE_UNAVAILABLE, "The gateway is shutting down",
                    correlationId, policyHeaders);
        }
    }

    // targetBaseUrl + targetPathPrefix + whatever matched the wildcard part of the pattern + query
    private URI targetUri(HttpServletRequest request, CompiledRoute match) {
        String rest = match.pattern()
                .extractPathWithinPattern(PathContainer.parsePath(request.getRequestURI()))
                .value();
        String url = stripTrailingSlash(match.route().getTargetBaseUrl())
                + stripTrailingSlash(match.route().getTargetPathPrefix());
        if (!rest.isEmpty()) {
            url += "/" + rest;
        }
        if (request.getQueryString() != null) {
            url += "?" + request.getQueryString();
        }
        return URI.create(url);
    }

    private String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private HttpHeaders requestHeaders(HttpServletRequest request, GatewayRoute route, String correlationId) {
        HttpHeaders headers = new HttpHeaders();
        Collections.list(request.getHeaderNames()).stream()
                .filter(name -> !HOP_BY_HOP.contains(name.toLowerCase(Locale.ROOT)))
                .forEach(name -> headers.addAll(name, Collections.list(request.getHeaders(name))));
        applyRules(headers, route, "REQUEST");
        headers.set(CORRELATION_ID, correlationId);
        return headers;
    }

    private HttpHeaders responseHeaders(HttpResponse<byte[]> response, GatewayRoute route) {
        HttpHeaders headers = new HttpHeaders();
        response.headers().map().forEach((name, values) -> {
            if (!name.startsWith(":") && !HOP_BY_HOP.contains(name.toLowerCase(Locale.ROOT))) {
                headers.addAll(name, values);
            }
        });
        applyRules(headers, route, "RESPONSE");
        return headers;
    }

    // ADD replaces any value already there, so a client cannot spoof a header the route sets
    private void applyRules(HttpHeaders headers, GatewayRoute route, String direction) {
        for (HeaderRule rule : route.getHeaderRules()) {
            if (direction.equals(rule.direction())) {
                if ("REMOVE".equals(rule.action())) {
                    headers.remove(rule.headerName());
                } else {
                    headers.set(rule.headerName(), rule.headerValue());
                }
            }
        }
    }

    // includes Authorization, so one caller cannot replay another caller's stored response
    private String fingerprint(HttpServletRequest request, byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((request.getRequestURI() + "\n" + request.getQueryString() + "\n"
                    + request.getHeader(HttpHeaders.AUTHORIZATION) + "\n").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest(body));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private String correlationId(HttpServletRequest request) {
        String correlationId = request.getHeader(CORRELATION_ID);
        if (correlationId == null || correlationId.isBlank() || correlationId.length() > 100) {
            return UUID.randomUUID().toString();
        }
        return correlationId;
    }

    private ResponseEntity<byte[]> respond(int status, HttpHeaders headers, byte[] body,
                                           String correlationId, HttpHeaders policyHeaders) {
        headers.putAll(policyHeaders);
        headers.set(CORRELATION_ID, correlationId);
        return ResponseEntity.status(status).headers(headers).body(body);
    }

    private ResponseEntity<byte[]> error(HttpStatus status, String message, String correlationId,
                                         HttpHeaders policyHeaders) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        byte[] body = objectMapper.writeValueAsBytes(
                new GatewayErrorResponse(status.value(), message, correlationId, LocalDateTime.now()));
        return respond(status.value(), headers, body, correlationId, policyHeaders);
    }
}
