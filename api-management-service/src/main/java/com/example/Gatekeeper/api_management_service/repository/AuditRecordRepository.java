package com.example.Gatekeeper.api_management_service.repository;

import com.example.Gatekeeper.api_management_service.entity.AuditRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditRecordRepository extends JpaRepository<AuditRecord, Long> {

    List<AuditRecord> findAllByOrganizationIdOrderByCreatedAtDesc(Long organizationId);
}
