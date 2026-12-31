package com.example.Gatekeeper.smart_gateway_service.model;

import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import org.springframework.web.util.pattern.PathPattern;

public record CompiledRoute(GatewayRoute route, PathPattern pattern) {
}
