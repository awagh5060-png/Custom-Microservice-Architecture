package com.example.Gatekeeper.api_management_service.dto.requestDto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationRequestDto {
    @NotBlank
    @Size(min = 1, max = 100)
    private String name ;
    @NotBlank
    @Size(min = 1, max = 100)
    // the slug is the first segment of every route path, so no pattern characters
    @Pattern(regexp = "[A-Za-z0-9_-]+", message = "may contain only letters, digits, - and _")
    private String slug ;
}
