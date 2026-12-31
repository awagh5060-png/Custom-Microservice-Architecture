package com.example.Gatekeeper.api_management_service.dto.responceDto;

import com.example.Gatekeeper.api_management_service.entity.Organization;
import com.example.Gatekeeper.api_management_service.entity.OrganizationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationResponseDto {

    private Long id;
    private String name ;
    private String slug ;
    private OrganizationStatus status ;
    private LocalDateTime createdAt ;
    private LocalDateTime updatedAt ;

    public static OrganizationResponseDto fromOrganization(Organization organization){
        OrganizationResponseDto organizationResponseDto = new OrganizationResponseDto();
        organizationResponseDto.setId(organization.getId());
        organizationResponseDto.setName(organization.getName());
        organizationResponseDto.setSlug(organization.getSlug());
        organizationResponseDto.setStatus(organization.getStatus());
        organizationResponseDto.setCreatedAt(organization.getCreatedAt());
        organizationResponseDto.setUpdatedAt(organization.getUpdatedAt());
        return organizationResponseDto;
    }
}
