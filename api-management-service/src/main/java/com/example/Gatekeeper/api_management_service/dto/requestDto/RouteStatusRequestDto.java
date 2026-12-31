package com.example.Gatekeeper.api_management_service.dto.requestDto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RouteStatusRequestDto {
    @NotNull
    private Boolean active;
}
