package com.example.Gatekeeper.api_management_service.dto.requestDto;

import com.example.Gatekeeper.api_management_service.entity.OrganizationStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationStatusRequestDto {
    @NotNull
    private OrganizationStatus status ;
}
