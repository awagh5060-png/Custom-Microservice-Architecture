package com.example.Gatekeeper.analyatic_service.responseDto;

import java.time.Instant;
import java.util.List;

public record UsageResponse(Instant from, Instant to, List<RouteUsage> routes) {
}
