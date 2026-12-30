package com.example.Gatekeeper.api_management_service.dto.responceDto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResponseDto {
    private String serviceStatus;

    private String dbStatus;

    private LocalDateTime timestamp;



}