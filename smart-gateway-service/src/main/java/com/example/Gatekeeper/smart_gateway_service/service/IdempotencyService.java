package com.example.Gatekeeper.smart_gateway_service.service;

import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import com.example.Gatekeeper.smart_gateway_service.exception.GatewayPolicyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Remembers the outcome of a POST per Idempotency-Key, so a retry does not reach the target twice.
@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);
    private static final Duration TTL = Duration.ofHours(24);

    // status 0 means the first request is still running or its outcome is unknown
    public record Entry(String fingerprint, int status, Map<String, List<String>> headers, byte[] body) {
    }

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public IdempotencyService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public String key(GatewayRoute route, String idempotencyKey) {
        return "gateway:idempotency:" + route.getOrganizationId() + ":" + route.getRouteId() + ":" + idempotencyKey;
    }

    /** Claims the key. Returns the stored response if this request has already been answered. */
    public Optional<Entry> begin(String key, String fingerprint) {
        Entry existing;
        try {
            String claim = objectMapper.writeValueAsString(new Entry(fingerprint, 0, Map.of(), null));
            if (Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, claim, TTL))) {
                return Optional.empty();
            }
            existing = objectMapper.readValue(redisTemplate.opsForValue().get(key), Entry.class);
        } catch (Exception exception) {
            throw new GatewayPolicyException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Idempotency check is temporarily unavailable");
        }
        if (!existing.fingerprint().equals(fingerprint)) {
            throw new GatewayPolicyException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Idempotency-Key was already used for a different request");
        }
        if (existing.status() == 0) {
            throw new GatewayPolicyException(HttpStatus.CONFLICT,
                    "A request with this Idempotency-Key is in progress or its outcome is unknown");
        }
        return Optional.of(existing);
    }

    // The target has already answered, so a Redis failure here must not turn into an error.
    public void complete(String key, Entry entry) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(entry), TTL);
        } catch (Exception exception) {
            log.warn("Could not store the response for an idempotent request", exception);
        }
    }

    /** Frees the key when the request never reached the target. */
    public void release(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception exception) {
            log.warn("Could not release an idempotency key", exception);
        }
    }
}
