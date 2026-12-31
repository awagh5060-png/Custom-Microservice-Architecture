package com.example.Gatekeeper.smart_gateway_service.model;

public record RateLimitResult(boolean allowed, long limit, long remaining, long retryAfterSeconds) {

    public static RateLimitResult skipped() {
        return new RateLimitResult(true, 0, 0, 0);
    }
}
