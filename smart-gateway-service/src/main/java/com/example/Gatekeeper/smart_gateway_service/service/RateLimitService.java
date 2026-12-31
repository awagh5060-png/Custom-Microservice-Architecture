package com.example.Gatekeeper.smart_gateway_service.service;

import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import com.example.Gatekeeper.smart_gateway_service.exception.GatewayPolicyException;
import com.example.Gatekeeper.smart_gateway_service.model.RateLimitResult;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

// Fixed one-minute window per organization, route and client address.
@Service
public class RateLimitService {

    private static final long WINDOW_SECONDS = 60;
    private static final DefaultRedisScript<String> SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('INCR', KEYS[1]); "
                    + "if current == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; "
                    + "return tostring(current) .. ':' .. tostring(redis.call('TTL', KEYS[1]));",
            String.class);

    private final StringRedisTemplate redisTemplate;

    public RateLimitService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public RateLimitResult check(GatewayRoute route, String clientIp) {
        if (route.getRequestsPerMinute() == null) {
            return RateLimitResult.skipped();
        }
        String key = "gateway:rate:" + route.getOrganizationId() + ":" + route.getRouteId() + ":"
                + clientIp.replace(':', '_');
        try {
            String[] values = redisTemplate.execute(SCRIPT, List.of(key), String.valueOf(WINDOW_SECONDS))
                    .split(":");
            long current = Long.parseLong(values[0]);
            long ttl = Math.max(Long.parseLong(values[1]), 1);
            long limit = route.getRequestsPerMinute();
            return new RateLimitResult(current <= limit, limit, Math.max(limit - current, 0), ttl);
        } catch (Exception exception) {
            throw new GatewayPolicyException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Rate limiting is temporarily unavailable");
        }
    }
}
