package com.example.Gatekeeper.api_management_service.dto.responceDto;

import java.nio.LongBuffer;

public class LoginResponseDto {
    private String token;
    private String tokenType;

    private long expiresInSeconds;
    private String role ; 
    private Long organizationId ;

    // Getters and setters
}