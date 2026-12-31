package com.example.Gatekeeper.api_management_service.dto.responceDto;

import com.example.Gatekeeper.api_management_service.entity.RouteConfigurationVersion;

import java.time.LocalDateTime;

public record RouteVersionResponseDto(Long id, String routeId, Long versionNumber, String changeType,
                                      String configurationSnapshot, LocalDateTime createdAt) {

    public static RouteVersionResponseDto from(RouteConfigurationVersion version) {
        return new RouteVersionResponseDto(version.getId(), version.getRouteId(), version.getVersionNumber(),
                version.getChangeType(), version.getConfigurationSnapshot(), version.getCreatedAt());
    }
}
