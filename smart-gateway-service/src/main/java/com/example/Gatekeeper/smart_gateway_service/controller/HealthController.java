package com.example.Gatekeeper.smart_gateway_service.controller;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.Gatekeeper.smart_gateway_service.responseDto.HeathResponse;






@RestController
@RequestMapping("/health")
public class HealthController {

    @Value("${info.app.name}")
    private  String serviceName  ; 
    @Value("${info.app.description}")
    private String serviceDescription ;
   
   
    @GetMapping
    public ResponseEntity<HeathResponse> healthCheck() {
        HeathResponse response = new HeathResponse(serviceName, serviceDescription,"UP");
        return ResponseEntity.ok(response);
    }
}