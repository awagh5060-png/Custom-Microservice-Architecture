package com.example.Gatekeeper.smart_gateway_service.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// A route as published by api-management-service. Fields the gateway does not use are ignored.
@Getter
@Setter
@NoArgsConstructor
public class GatewayRoute {
    private Long organizationId;
    private String routeId;
    private String pathPattern;
    private String targetBaseUrl;
    private String targetPathPrefix;
    private Integer requestsPerMinute;
    private Integer responseTimeoutMs;
    private boolean idempotencyEnabled;
    private Set<String> allowedMethods = new HashSet<>();
    private List<HeaderRule> headerRules = new ArrayList<>();
}
