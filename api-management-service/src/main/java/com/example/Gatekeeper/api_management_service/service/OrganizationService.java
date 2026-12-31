package com.example.Gatekeeper.api_management_service.service;


import com.example.Gatekeeper.api_management_service.dto.requestDto.OrganizationRequestDto;
import com.example.Gatekeeper.api_management_service.dto.requestDto.TenantAdminRequestDto;
import com.example.Gatekeeper.api_management_service.dto.requestDto.TenantOrganizationRequestDto;
import com.example.Gatekeeper.api_management_service.event.GatewayConfigurationChangeEvent;
import com.example.Gatekeeper.api_management_service.dto.responceDto.OrganizationResponseDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.TenantAdminResponseDto;
import com.example.Gatekeeper.api_management_service.entity.ManagementUser;
import com.example.Gatekeeper.api_management_service.entity.Organization;
import com.example.Gatekeeper.api_management_service.entity.OrganizationStatus;
import com.example.Gatekeeper.api_management_service.repository.ApiRouteRepository;
import com.example.Gatekeeper.api_management_service.repository.ManagementUserRepository;
import com.example.Gatekeeper.api_management_service.repository.OrganizationRepository;
import com.example.Gatekeeper.api_management_service.repository.RoleRepository;
import jakarta.transaction.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class OrganizationService {
    private OrganizationRepository organizationRepository;
    private AuditService auditService;

    private final ManagementUserRepository managementUserRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantContext tenantContext;
    private final ApiRouteRepository apiRouteRepository;
    private final ApplicationEventPublisher eventPublisher;

    public OrganizationService(OrganizationRepository organizationRepository, AuditService auditService,
                               ManagementUserRepository managementUserRepository,
                               RoleRepository roleRepository, PasswordEncoder passwordEncoder,
                               TenantContext tenantContext, ApplicationEventPublisher eventPublisher,
                               ApiRouteRepository apiRouteRepository) {
        this.apiRouteRepository = apiRouteRepository;
        this.tenantContext = tenantContext;
        this.eventPublisher = eventPublisher;
        this.organizationRepository = organizationRepository;
        this.auditService = auditService;
        this.managementUserRepository = managementUserRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public OrganizationResponseDto create(OrganizationRequestDto requestDto) {
        Long startedAt = System.currentTimeMillis();

        checkunique(requestDto.getName(), requestDto.getSlug(), null);
        Organization organization = new Organization();
        organization.setName(requestDto.getName());
        organization.setSlug(requestDto.getSlug());
        organization.setStatus(OrganizationStatus.PENDING);
        organization.setCreatedAt(LocalDateTime.now());
        organization.setUpdatedAt(LocalDateTime.now());

        organizationRepository.save(organization);

        auditService.record(organization, "CREATED_ORGANIZATION", "ORGANIZATION",
                organization.getId().toString(), startedAt, "organization created " +
                        "in pending status");
        return OrganizationResponseDto.fromOrganization(organization);
    }

    @Transactional
    public List<OrganizationResponseDto> readAll() {
        return organizationRepository.findAllByStatusNot(OrganizationStatus.DEACTIVATED)
                .stream()
                .map(OrganizationResponseDto::fromOrganization)
                .toList();
    }

    @Transactional
    public OrganizationResponseDto readOne(Long id) {
        return OrganizationResponseDto.fromOrganization(findOrganization(id));
    }

    @Transactional
    public OrganizationResponseDto update(Long id, OrganizationRequestDto requestDto) {
        Long startedAt = System.currentTimeMillis();

        Organization organization = findOrganization(id);
        checkunique(requestDto.getName(), requestDto.getSlug(), id);
        if (!organization.getSlug().equals(requestDto.getSlug())
                && !apiRouteRepository.findAllByOrganizationId(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The slug cannot change while the organization has routes");
        }
        organization.setName(requestDto.getName());
        organization.setSlug(requestDto.getSlug());
        organization.setUpdatedAt(LocalDateTime.now());

        organizationRepository.save(organization);

        auditService.record(organization, "UPDATED_ORGANIZATION", "ORGANIZATION",
                id.toString(), startedAt, "organization name and slug updated");
        publishChange("ORGANIZATION_UPDATED", id);
        return OrganizationResponseDto.fromOrganization(organization);
    }

    @Transactional
    public OrganizationResponseDto changeStatus(Long id, OrganizationStatus status) {
        Long startedAt = System.currentTimeMillis();

        Organization organization = findOrganization(id);
        OrganizationStatus current = organization.getStatus();
        checktransition(current, status);
        organization.setStatus(status);
        organization.setUpdatedAt(LocalDateTime.now());

        organizationRepository.save(organization);

        auditService.record(organization, "CHANGED_ORGANIZATION_STATUS", "ORGANIZATION",
                id.toString(), startedAt, "status changed from " + current + " to " + status);
        publishChange("ORGANIZATION_" + status, id);
        return OrganizationResponseDto.fromOrganization(organization);
    }

    //soft delete, the row stays for audit and foreign keys
    @Transactional
    public void delete(Long id) {
        Long startedAt = System.currentTimeMillis();

        Organization organization = findOrganization(id);
        organization.setStatus(OrganizationStatus.DEACTIVATED);
        organization.setDeletedAt(LocalDateTime.now());
        organization.setUpdatedAt(LocalDateTime.now());

        organizationRepository.save(organization);

        auditService.record(organization, "DELETED_ORGANIZATION", "ORGANIZATION",
                id.toString(), startedAt, "organization deactivated");
        publishChange("ORGANIZATION_DEACTIVATED", id);
    }

    // an organization has at most one tenant admin (organization_id is unique in management_users)
    @Transactional
    public TenantAdminResponseDto createTenantAdmin(Long organizationId, TenantAdminRequestDto requestDto) {
        Long startedAt = System.currentTimeMillis();

        Organization organization = findOrganization(organizationId);
        if (managementUserRepository.existsByOrganizationId(organizationId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Organization already has a tenant admin");
        }
        checkUsernameFree(requestDto.getUsername());

        ManagementUser user = new ManagementUser();
        user.setOrganization(organization);
        user.setRole(roleRepository.findByName("TENANT_ADMIN").orElseThrow());
        user.setUsername(requestDto.getUsername());
        user.setPasswordHash(passwordEncoder.encode(requestDto.getPassword()));
        user.setEnabled(true);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());

        managementUserRepository.save(user);

        auditService.record(organization, "CREATED_TENANT_ADMIN", "TENANT_ADMIN",
                user.getId().toString(), startedAt, "tenant admin " + user.getUsername() + " created");
        return TenantAdminResponseDto.fromUser(user);
    }

    @Transactional
    public TenantAdminResponseDto getTenantAdmin(Long organizationId) {
        findOrganization(organizationId);
        return TenantAdminResponseDto.fromUser(findTenantAdmin(organizationId));
    }

    @Transactional
    public TenantAdminResponseDto updateTenantAdmin(Long organizationId, TenantAdminRequestDto requestDto) {
        Long startedAt = System.currentTimeMillis();

        Organization organization = findOrganization(organizationId);
        ManagementUser user = findTenantAdmin(organizationId);
        if (!user.getUsername().equalsIgnoreCase(requestDto.getUsername())) {
            checkUsernameFree(requestDto.getUsername());
        }
        user.setUsername(requestDto.getUsername());
        user.setPasswordHash(passwordEncoder.encode(requestDto.getPassword()));
        user.setUpdatedAt(LocalDateTime.now());

        managementUserRepository.save(user);

        auditService.record(organization, "UPDATED_TENANT_ADMIN", "TENANT_ADMIN",
                user.getId().toString(), startedAt, "tenant admin username and password updated");
        return TenantAdminResponseDto.fromUser(user);
    }

    //hard delete, so the organization can get a new tenant admin
    @Transactional
    public void deleteTenantAdmin(Long organizationId) {
        Long startedAt = System.currentTimeMillis();

        Organization organization = findOrganization(organizationId);
        ManagementUser user = findTenantAdmin(organizationId);

        managementUserRepository.delete(user);

        auditService.record(organization, "DELETED_TENANT_ADMIN", "TENANT_ADMIN",
                user.getId().toString(), startedAt, "tenant admin " + user.getUsername() + " deleted");
    }

    private ManagementUser findTenantAdmin(Long organizationId) {
        return managementUserRepository.findByOrganizationId(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Tenant admin not found"));
    }

    private void checkUsernameFree(String username) {
        if (managementUserRepository.existsByUsernameIgnoreCase(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
    }

    @Transactional
    public OrganizationResponseDto getOwnOrganization() {
        return OrganizationResponseDto.fromOrganization(tenantContext.getOrganization());
    }

    // tenants may rename their organization, but the slug (their path prefix) stays
    @Transactional
    public OrganizationResponseDto updateOwnOrganization(TenantOrganizationRequestDto requestDto) {
        Long startedAt = System.currentTimeMillis();

        Organization organization = tenantContext.getOrganization();
        checkunique(requestDto.getName(), organization.getSlug(), organization.getId());
        organization.setName(requestDto.getName());
        organization.setUpdatedAt(LocalDateTime.now());

        auditService.record(organization, "UPDATED_OWN_ORGANIZATION", "ORGANIZATION",
                organization.getId().toString(), startedAt, "organization name updated");
        return OrganizationResponseDto.fromOrganization(organization);
    }

    private void publishChange(String changeType, Long organizationId) {
        eventPublisher.publishEvent(GatewayConfigurationChangeEvent.of(changeType, organizationId, null, null));
    }

    private Organization findOrganization(Long id) {
        return organizationRepository.findByIdAndStatusNot(id, OrganizationStatus.DEACTIVATED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Organization not found"));
    }

    private void checktransition(OrganizationStatus from, OrganizationStatus to) {
        boolean allowed = switch (to) {
            case ACTIVE -> from == OrganizationStatus.PENDING || from == OrganizationStatus.SUSPENDED;
            case SUSPENDED -> from == OrganizationStatus.ACTIVE;
            case PENDING, DEACTIVATED -> false;
        };
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Status cannot change from " + from + " to " + to);
        }
    }

    private void checkunique(String name, String slug, Long currentId) {
        Organization current = currentId == null ?
                null : organizationRepository.
                findById(currentId).orElse(null);

        if (organizationRepository.existsByNameIgnoreCase(name)
                && (current == null || !current.getName().equalsIgnoreCase(name))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Organization name already exists");
        }

        if (organizationRepository.existsBySlugIgnoreCase(slug)
                && (current == null || !current.getSlug().equalsIgnoreCase(slug))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Organization slug already exists");
        }
    }

}
