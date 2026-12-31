package com.example.Gatekeeper.smart_gateway_service.dto;

import java.time.LocalDateTime;

public record GatewayErrorResponse(int status, String message, String correlationId, LocalDateTime timestamp) {
}
