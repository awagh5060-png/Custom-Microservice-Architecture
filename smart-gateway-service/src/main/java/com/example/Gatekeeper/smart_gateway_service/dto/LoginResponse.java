package com.example.Gatekeeper.smart_gateway_service.dto;

public record LoginResponse(String token, String tokenType, long expiresInSeconds, String role, Long organizationId) {
}
