package com.example.Gatekeeper.analyatic_service.responseDto;

public record RouteUsage(String routeId, long totalRequests, long errorCount, double averageDurationMs) {
}
