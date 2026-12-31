package com.example.Gatekeeper.api_management_service.dto.responceDto;

import com.example.Gatekeeper.api_management_service.entity.ApiRoute;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public record RouteResponseDto(Long id, Long organizationId, String routeId, String name, String pathPattern,
                               String targetBaseUrl, String targetPathPrefix, Integer requestsPerMinute,
                               Integer responseTimeoutMs, boolean idempotencyEnabled, boolean active,
                               Long configurationVersion, Set<String> allowedMethods,
                               List<HeaderRuleResponseDto> headerRules,
                               LocalDateTime createdAt, LocalDateTime updatedAt) {

    public static RouteResponseDto from(ApiRoute route) {
        return new RouteResponseDto(route.getId(), route.getOrganization().getId(), route.getRouteId(),
                route.getName(), route.getPathPattern(), route.getTargetBaseUrl(), route.getTargetPathPrefix(),
                route.getRequestsPerMinute(), route.getResponseTimeoutMs(), route.isIdempotencyEnabled(),
                route.isActive(), route.getConfigurationVersion(), Set.copyOf(route.getAllowedMethods()),
                route.getHeaderRules().stream().map(HeaderRuleResponseDto::from).toList(),
                route.getCreatedAt(), route.getUpdatedAt());
    }
}
