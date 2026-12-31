package com.example.Gatekeeper.api_management_service.dto.responceDto;

import com.example.Gatekeeper.api_management_service.entity.RouteHeaderRule;

public record HeaderRuleResponseDto(Long id, String direction, String action,
                                    String headerName, String headerValue) {

    public static HeaderRuleResponseDto from(RouteHeaderRule rule) {
        return new HeaderRuleResponseDto(rule.getId(), rule.getDirection(), rule.getAction(),
                rule.getHeaderName(), rule.getHeaderValue());
    }
}
