package com.example.Gatekeeper.api_management_service.controller;

import com.example.Gatekeeper.api_management_service.dto.requestDto.TenantOrganizationRequestDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.OrganizationResponseDto;
import com.example.Gatekeeper.api_management_service.service.OrganizationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tenant/organization")
public class TenantOrganizationController {

    private final OrganizationService organizationService;

    public TenantOrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public ResponseEntity<OrganizationResponseDto> getOwn() {
        return ResponseEntity.ok(organizationService.getOwnOrganization());
    }

    @PutMapping
    public ResponseEntity<OrganizationResponseDto> updateOwn(
            @Valid @RequestBody TenantOrganizationRequestDto request) {
        return ResponseEntity.ok(organizationService.updateOwnOrganization(request));
    }
}
