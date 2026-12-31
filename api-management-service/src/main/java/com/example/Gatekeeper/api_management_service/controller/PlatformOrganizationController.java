package com.example.Gatekeeper.api_management_service.controller;


import com.example.Gatekeeper.api_management_service.dto.requestDto.OrganizationRequestDto;
import com.example.Gatekeeper.api_management_service.dto.requestDto.OrganizationStatusRequestDto;
import com.example.Gatekeeper.api_management_service.dto.requestDto.TenantAdminRequestDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.OrganizationResponseDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.TenantAdminResponseDto;
import com.example.Gatekeeper.api_management_service.service.OrganizationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("api/platform/organizations")
public class PlatformOrganizationController {

     private final OrganizationService organizationService;
     public PlatformOrganizationController(OrganizationService organizationService){
       this.organizationService = organizationService;
        }

       //create
        @PostMapping
        public ResponseEntity<OrganizationResponseDto> create(@Valid @RequestBody
                                  OrganizationRequestDto requestDto ){
         return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.create(requestDto));
        }

        //read all
        @GetMapping
        public ResponseEntity<List<OrganizationResponseDto>> readAll(){
         return ResponseEntity.ok(organizationService.readAll());
        }

        // read one
        @GetMapping("/{id}")
        public ResponseEntity<OrganizationResponseDto> readOne(@PathVariable Long id){
         return ResponseEntity.ok(organizationService.readOne(id));
        }

        //update
        @PutMapping("/{id}")
        public ResponseEntity<OrganizationResponseDto> update(@PathVariable Long id, @Valid @RequestBody
                                  OrganizationRequestDto requestDto ){
         return ResponseEntity.ok(organizationService.update(id, requestDto));
        }

        // patch
        @PatchMapping("/{id}/status")
        public ResponseEntity<OrganizationResponseDto> changeStatus(@PathVariable("id") Long id, @Valid @RequestBody
                                  OrganizationStatusRequestDto requestDto ){
         return ResponseEntity.ok(organizationService.changeStatus(id, requestDto.getStatus()));
        }

        //delete
        @DeleteMapping("/{id}")
        public ResponseEntity<Void> delete(@PathVariable Long id){
         organizationService.delete(id);
         return ResponseEntity.noContent().build();
        }

        // CRUD --> Tenant Admins
        @PostMapping("/{organizationId}/tenant-admin")
        public ResponseEntity<TenantAdminResponseDto> createTenantAdmin(@PathVariable Long organizationId,
                                  @Valid @RequestBody TenantAdminRequestDto requestDto){
         return ResponseEntity.status(HttpStatus.CREATED)
                 .body(organizationService.createTenantAdmin(organizationId, requestDto));
        }

        @GetMapping("/{organizationId}/tenant-admin")
        public ResponseEntity<TenantAdminResponseDto> getTenantAdmin(@PathVariable Long organizationId){
         return ResponseEntity.ok(organizationService.getTenantAdmin(organizationId));
        }

        @PutMapping("/{organizationId}/tenant-admin")
        public ResponseEntity<TenantAdminResponseDto> updateTenantAdmin(@PathVariable Long organizationId,
                                  @Valid @RequestBody TenantAdminRequestDto requestDto){
         return ResponseEntity.ok(organizationService.updateTenantAdmin(organizationId, requestDto));
        }

        @DeleteMapping("/{organizationId}/tenant-admin")
        public ResponseEntity<Void> deleteTenantAdmin(@PathVariable Long organizationId){
         organizationService.deleteTenantAdmin(organizationId);
         return ResponseEntity.noContent().build();
        }

}
