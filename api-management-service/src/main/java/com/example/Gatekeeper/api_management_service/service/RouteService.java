package com.example.Gatekeeper.api_management_service.service;

import com.example.Gatekeeper.api_management_service.dto.requestDto.HeaderRuleRequestDto;
import com.example.Gatekeeper.api_management_service.dto.requestDto.RouteRequestDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.AuditRecordResponseDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.RouteResponseDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.RouteVersionResponseDto;
import com.example.Gatekeeper.api_management_service.entity.*;
import com.example.Gatekeeper.api_management_service.event.GatewayConfigurationChangeEvent;
import com.example.Gatekeeper.api_management_service.repository.ApiRouteRepository;
import com.example.Gatekeeper.api_management_service.repository.AuditRecordRepository;
import com.example.Gatekeeper.api_management_service.repository.RouteConfigurationVersionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.pattern.PathPatternParser;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class RouteService {

    private static final Set<String> METHODS = Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    private static final Pattern HEADER_NAME = Pattern.compile("[A-Za-z0-9!#$%&'*+.^_`|~-]+");
    // the gateway manages these itself
    private static final Set<String> RESERVED_HEADERS = Set.of("connection", "content-length", "expect",
            "host", "upgrade", "transfer-encoding", "keep-alive", "te", "trailer");

    private final ApiRouteRepository apiRouteRepository;
    private final RouteConfigurationVersionRepository versionRepository;
    private final AuditRecordRepository auditRecordRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    public RouteService(ApiRouteRepository apiRouteRepository,
                        RouteConfigurationVersionRepository versionRepository,
                        AuditRecordRepository auditRecordRepository, TenantContext tenantContext,
                        AuditService auditService, ObjectMapper objectMapper,
                        ApplicationEventPublisher eventPublisher) {
        this.apiRouteRepository = apiRouteRepository;
        this.versionRepository = versionRepository;
        this.auditRecordRepository = auditRecordRepository;
        this.tenantContext = tenantContext;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public RouteResponseDto create(RouteRequestDto request) {
        long startedAt = System.currentTimeMillis();
        Organization organization = tenantContext.getOrganization();
        validate(request, organization);
        if (apiRouteRepository.existsByOrganizationIdAndRouteId(organization.getId(), request.getRouteId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Route ID already exists for this organization");
        }

        ApiRoute route = new ApiRoute();
        route.setOrganization(organization);
        // a route ID can be reused after a delete, so continue its version history
        route.setConfigurationVersion(versions(organization, request.getRouteId()).stream()
                .findFirst().map(v -> v.getVersionNumber() + 1).orElse(1L));
        route.setCreatedAt(LocalDateTime.now());
        apply(route, request);
        apiRouteRepository.save(route);

        recordChange(route, "CREATED", "CREATE_ROUTE", startedAt);
        return RouteResponseDto.from(route);
    }

    @Transactional(readOnly = true)
    public List<RouteResponseDto> findAllForTenant() {
        return apiRouteRepository.findAllByOrganizationId(tenantContext.getOrganization().getId())
                .stream().map(RouteResponseDto::from).toList();
    }

    @Transactional(readOnly = true)
    public RouteResponseDto findById(Long id) {
        return RouteResponseDto.from(ownedRoute(id));
    }

    @Transactional
    public RouteResponseDto update(Long id, RouteRequestDto request) {
        long startedAt = System.currentTimeMillis();
        ApiRoute route = ownedRoute(id);
        if (!route.getRouteId().equals(request.getRouteId())) {
            throw badRequest("routeId cannot be changed");
        }
        validate(request, route.getOrganization());
        route.setConfigurationVersion(route.getConfigurationVersion() + 1);
        apply(route, request);
        apiRouteRepository.flush(); // assigns IDs to the new header rules

        recordChange(route, "UPDATED", "UPDATE_ROUTE", startedAt);
        return RouteResponseDto.from(route);
    }

    @Transactional
    public RouteResponseDto changeStatus(Long id, boolean active) {
        long startedAt = System.currentTimeMillis();
        ApiRoute route = ownedRoute(id);
        route.setActive(active);
        route.setConfigurationVersion(route.getConfigurationVersion() + 1);
        route.setUpdatedAt(LocalDateTime.now());

        recordChange(route, active ? "ACTIVATED" : "DEACTIVATED",
                active ? "ACTIVATE_ROUTE" : "DEACTIVATE_ROUTE", startedAt);
        return RouteResponseDto.from(route);
    }

    @Transactional
    public void delete(Long id) {
        long startedAt = System.currentTimeMillis();
        ApiRoute route = ownedRoute(id);
        route.setConfigurationVersion(route.getConfigurationVersion() + 1);
        route.setUpdatedAt(LocalDateTime.now());

        recordChange(route, "DELETED", "DELETE_ROUTE", startedAt);
        apiRouteRepository.delete(route);
    }

    @Transactional(readOnly = true)
    public List<RouteVersionResponseDto> getVersions(String routeId) {
        return versions(tenantContext.getOrganization(), routeId)
                .stream().map(RouteVersionResponseDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<AuditRecordResponseDto> getAuditRecords() {
        return auditRecordRepository
                .findAllByOrganizationIdOrderByCreatedAtDesc(tenantContext.getOrganization().getId())
                .stream().map(AuditRecordResponseDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<RouteResponseDto> findAllActiveForGateway() {
        return apiRouteRepository.findAllByActiveTrueAndOrganizationStatus(OrganizationStatus.ACTIVE)
                .stream().map(RouteResponseDto::from).toList();
    }

    private List<RouteConfigurationVersion> versions(Organization organization, String routeId) {
        return versionRepository.findAllByOrganizationIdAndRouteIdOrderByVersionNumberDesc(
                organization.getId(), routeId);
    }

    private ApiRoute ownedRoute(Long id) {
        return apiRouteRepository.findByIdAndOrganizationId(id, tenantContext.getOrganization().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Route not found"));
    }

    private void apply(ApiRoute route, RouteRequestDto request) {
        route.setRouteId(request.getRouteId());
        route.setName(request.getName());
        route.setPathPattern(request.getPathPattern());
        route.setTargetBaseUrl(request.getTargetBaseUrl());
        route.setTargetPathPrefix(request.getTargetPathPrefix());
        route.setRequestsPerMinute(request.getRequestsPerMinute());
        route.setResponseTimeoutMs(request.getResponseTimeoutMs());
        route.setIdempotencyEnabled(request.isIdempotencyEnabled());
        route.setActive(request.isActive());
        route.setUpdatedAt(LocalDateTime.now());
        route.setAllowedMethods(request.getAllowedMethods().stream()
                .map(method -> method.toUpperCase(Locale.ROOT))
                .collect(Collectors.toCollection(HashSet::new)));

        route.getHeaderRules().clear();
        for (HeaderRuleRequestDto ruleRequest : request.getHeaderRules()) {
            RouteHeaderRule rule = new RouteHeaderRule();
            rule.setRoute(route);
            rule.setDirection(ruleRequest.getDirection().toUpperCase(Locale.ROOT));
            rule.setAction(ruleRequest.getAction().toUpperCase(Locale.ROOT));
            rule.setHeaderName(ruleRequest.getHeaderName());
            rule.setHeaderValue(ruleRequest.getHeaderValue());
            rule.setCreatedAt(LocalDateTime.now());
            rule.setUpdatedAt(LocalDateTime.now());
            route.getHeaderRules().add(rule);
        }
    }

    private void validate(RouteRequestDto request, Organization organization) {
        String tenantPrefix = "/" + organization.getSlug() + "/";
        if (!request.getPathPattern().startsWith(tenantPrefix)) {
            throw badRequest("pathPattern must start with the tenant prefix " + tenantPrefix);
        }
        try {
            PathPatternParser.defaultInstance.parse(request.getPathPattern());
        } catch (IllegalArgumentException exception) {
            throw badRequest("pathPattern is not a valid path pattern");
        }
        if (!request.getTargetPathPrefix().startsWith("/")) {
            throw badRequest("targetPathPrefix must start with /");
        }
        try {
            URI uri = URI.create(request.getTargetBaseUrl() + request.getTargetPathPrefix());
            if (uri.getHost() == null || uri.getQuery() != null || uri.getFragment() != null
                    || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw badRequest("targetBaseUrl and targetPathPrefix must form a valid HTTP or HTTPS URL");
        }
        for (String method : request.getAllowedMethods()) {
            if (!METHODS.contains(method.toUpperCase(Locale.ROOT))) {
                throw badRequest("Unsupported HTTP method: " + method);
            }
        }
        request.getHeaderRules().forEach(this::validate);
    }

    private void validate(HeaderRuleRequestDto rule) {
        String direction = rule.getDirection().toUpperCase(Locale.ROOT);
        String action = rule.getAction().toUpperCase(Locale.ROOT);
        if (!direction.equals("REQUEST") && !direction.equals("RESPONSE")) {
            throw badRequest("Header direction must be REQUEST or RESPONSE");
        }
        if (!action.equals("ADD") && !action.equals("REMOVE")) {
            throw badRequest("Header action must be ADD or REMOVE");
        }
        if (!HEADER_NAME.matcher(rule.getHeaderName()).matches()
                || RESERVED_HEADERS.contains(rule.getHeaderName().toLowerCase(Locale.ROOT))) {
            throw badRequest("Header name is not allowed: " + rule.getHeaderName());
        }
        String value = rule.getHeaderValue();
        if (action.equals("ADD") && (value == null || value.isBlank()
                || value.contains("\r") || value.contains("\n"))) {
            throw badRequest("ADD header rules require a single-line headerValue");
        }
    }

    private void recordChange(ApiRoute route, String changeType, String action, long startedAt) {
        Organization organization = route.getOrganization();

        RouteConfigurationVersion version = new RouteConfigurationVersion();
        version.setOrganization(organization);
        version.setRouteId(route.getRouteId());
        version.setVersionNumber(route.getConfigurationVersion());
        version.setChangeType(changeType);
        version.setConfigurationSnapshot(objectMapper.writeValueAsString(RouteResponseDto.from(route)));
        version.setCreatedAt(LocalDateTime.now());
        versionRepository.save(version);

        auditService.record(organization, action, "API_ROUTE", route.getRouteId(), startedAt,
                "route configuration version " + route.getConfigurationVersion());
        eventPublisher.publishEvent(GatewayConfigurationChangeEvent.of(changeType, organization.getId(),
                route.getRouteId(), route.getConfigurationVersion()));
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
