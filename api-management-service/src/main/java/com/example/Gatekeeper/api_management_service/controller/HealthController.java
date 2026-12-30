package com.example.Gatekeeper.api_management_service.controller;

import java.time.LocalDateTime;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.Gatekeeper.api_management_service.dto.responceDto.ResponseDto;
import com.example.Gatekeeper.api_management_service.service.HealthService;




@RestController
@RequestMapping("/health") 
public class HealthController {

    public HealthService healthService;
    
    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping
    public ResponseEntity<ResponseDto> getMethodName() {
        String dbStatus = healthService.getHealth();
        ResponseDto response = new ResponseDto("UP", dbStatus, LocalDateTime.now());
        return ResponseEntity.ok(response);
    }
    
   
   
}