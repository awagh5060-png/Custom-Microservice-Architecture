package com.example.Gatekeeper.api_management_service.dto.responceDto;

import com.example.Gatekeeper.api_management_service.entity.ManagementUser;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
public class TenantAdminResponseDto {
    private Long id;
    private Long organizationId;
    private String username;
    private boolean enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static TenantAdminResponseDto fromUser(ManagementUser user) {
        return new TenantAdminResponseDto(user.getId(), user.getOrganization().getId(),
                user.getUsername(), user.isEnabled(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
