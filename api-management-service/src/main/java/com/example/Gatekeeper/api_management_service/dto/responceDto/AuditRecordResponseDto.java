package com.example.Gatekeeper.api_management_service.dto.responceDto;

import com.example.Gatekeeper.api_management_service.entity.AuditRecord;

import java.time.LocalDateTime;

public record AuditRecordResponseDto(Long id, String actor, String action, String resourceType,
                                     String resourceId, String correlationId, Long durationMs,
                                     String result, String details, LocalDateTime createdAt) {

    public static AuditRecordResponseDto from(AuditRecord record) {
        return new AuditRecordResponseDto(record.getId(), record.getActor(), record.getAction(),
                record.getResourceType(), record.getResourceId(), record.getCorrelationId(),
                record.getDurationMs(), record.getResult(), record.getDetails(), record.getCreatedAt());
    }
}
