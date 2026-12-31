package com.example.Gatekeeper.api_management_service.dto.requestDto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TenantAdminRequestDto {
    @NotBlank
    @Size(max = 100)
    private String username;
    // BCrypt accepts at most 72 bytes
    @NotBlank
    @Size(min = 8, max = 72)
    private String password;
}
