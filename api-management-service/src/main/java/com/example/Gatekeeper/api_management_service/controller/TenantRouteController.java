package com.example.Gatekeeper.api_management_service.controller;

import com.example.Gatekeeper.api_management_service.dto.requestDto.RouteRequestDto;
import com.example.Gatekeeper.api_management_service.dto.requestDto.RouteStatusRequestDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.AuditRecordResponseDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.RouteResponseDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.RouteVersionResponseDto;
import com.example.Gatekeeper.api_management_service.service.RouteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tenant")
public class TenantRouteController {

    private final RouteService routeService;

    public TenantRouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    @PostMapping("/routes")
    public ResponseEntity<RouteResponseDto> create(@Valid @RequestBody RouteRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeService.create(request));
    }

    @GetMapping("/routes")
    public ResponseEntity<List<RouteResponseDto>> findAll() {
        return ResponseEntity.ok(routeService.findAllForTenant());
    }

    @GetMapping("/routes/{id}")
    public ResponseEntity<RouteResponseDto> findById(@PathVariable Long id) {
        return ResponseEntity.ok(routeService.findById(id));
    }

    @PutMapping("/routes/{id}")
    public ResponseEntity<RouteResponseDto> update(@PathVariable Long id,
                                                   @Valid @RequestBody RouteRequestDto request) {
        return ResponseEntity.ok(routeService.update(id, request));
    }

    @PatchMapping("/routes/{id}/status")
    public ResponseEntity<RouteResponseDto> changeStatus(@PathVariable Long id,
                                                         @Valid @RequestBody RouteStatusRequestDto request) {
        return ResponseEntity.ok(routeService.changeStatus(id, request.getActive()));
    }

    @DeleteMapping("/routes/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        routeService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/route-versions/{routeId}")
    public ResponseEntity<List<RouteVersionResponseDto>> getVersions(@PathVariable String routeId) {
        return ResponseEntity.ok(routeService.getVersions(routeId));
    }

    @GetMapping("/audit-records")
    public ResponseEntity<List<AuditRecordResponseDto>> getAuditRecords() {
        return ResponseEntity.ok(routeService.getAuditRecords());
    }
}
