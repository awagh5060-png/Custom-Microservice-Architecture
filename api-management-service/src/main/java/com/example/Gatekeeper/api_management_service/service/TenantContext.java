package com.example.Gatekeeper.api_management_service.service;

import com.example.Gatekeeper.api_management_service.entity.Organization;
import com.example.Gatekeeper.api_management_service.entity.OrganizationStatus;
import com.example.Gatekeeper.api_management_service.repository.OrganizationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

// The tenant always comes from the signed token, never from the request.
@Component
public class TenantContext {

    private final OrganizationRepository organizationRepository;

    public TenantContext(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    public Organization getOrganization() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                && token.getToken().getClaim("organizationId") instanceof Number id) {
            return organizationRepository.findById(id.longValue())
                    .filter(organization -> organization.getStatus() == OrganizationStatus.ACTIVE)
                    .orElseThrow(() -> forbidden("The organization is not active"));
        }
        throw forbidden("Tenant identity is missing");
    }

    private ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }
}
