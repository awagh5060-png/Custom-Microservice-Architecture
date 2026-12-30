package com.example.Gatekeeper.smart_gateway_service.responseDto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class HeathResponse {
    private String serviceName;
    private String serviceDescription;
    private String status;
   
    
    public HeathResponse(String serviceName, String serviceDescription , String status) {
        this.serviceName = serviceName;
        this.serviceDescription = serviceDescription;
        this.status = status;
    }


}