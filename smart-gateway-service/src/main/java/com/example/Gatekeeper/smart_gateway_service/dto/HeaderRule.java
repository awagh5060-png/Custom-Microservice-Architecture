package com.example.Gatekeeper.smart_gateway_service.dto;

public record HeaderRule(String direction, String action, String headerName, String headerValue) {
}
