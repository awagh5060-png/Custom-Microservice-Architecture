package com.example.Gatekeeper.api_management_service.dto.responceDto;

import java.time.LocalDateTime;
import java.util.Map;

public record ErrorResponseDto(int status, String message, Map<String, String> errors, LocalDateTime timestamp) {
}
