package com.example.Gatekeeper.api_management_service.service;

import com.example.Gatekeeper.api_management_service.entity.AuditRecord;
import com.example.Gatekeeper.api_management_service.entity.Organization;
import com.example.Gatekeeper.api_management_service.repository.AuditRecordRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

@Service
public class AuditService {
    private AuditRecordRepository auditRecordRepository;

    public AuditService(AuditRecordRepository auditRecordRepository) {
        this.auditRecordRepository = auditRecordRepository;
    }

    public void record(Organization organization, String action, String resourceType,
                       String resourceId, Long startedAt, String details) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        AuditRecord auditRecord = new AuditRecord();
        auditRecord.setOrganization(organization);
        auditRecord.setActor(authentication == null ? "system" : authentication.getName());
        auditRecord.setAction(action);
        auditRecord.setResourceType(resourceType);
        auditRecord.setResourceId(resourceId);
        auditRecord.setDurationMs(System.currentTimeMillis() - startedAt);
        auditRecord.setResult("SUCCESS");
        auditRecord.setDetails(details);
        auditRecord.setCreatedAt(LocalDateTime.now());
        auditRecord.setCorrelationId(correlationId());

        auditRecordRepository.save(auditRecord);
    }

    private String correlationId() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            String id = attributes.getRequest().getHeader("X-Correlation-ID");
            return id == null || id.length() <= 100 ? id : id.substring(0, 100);
        }
        return null;
    }
}
