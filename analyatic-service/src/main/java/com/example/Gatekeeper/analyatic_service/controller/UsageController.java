package com.example.Gatekeeper.analyatic_service.controller;

import com.example.Gatekeeper.analyatic_service.responseDto.UsageResponse;
import com.example.Gatekeeper.analyatic_service.service.UsageService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;

@RestController
@RequestMapping("/api/analytics/usage")
public class UsageController {

    private final UsageService usageService;

    public UsageController(UsageService usageService) {
        this.usageService = usageService;
    }

    // The organization comes only from the token, so no request can ask for another tenant's numbers.
    @GetMapping
    public UsageResponse usage(@AuthenticationPrincipal Jwt jwt,
                               @RequestParam(required = false) Instant from,
                               @RequestParam(required = false) Instant to) {
        Number organizationId = jwt.getClaim("organizationId");
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The token has no organization");
        }
        Instant end = to != null ? to : Instant.now();
        requireStorable(end);
        Instant start = from != null ? from : end.minus(Duration.ofHours(24));
        requireStorable(start);
        if (!start.isBefore(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be before to");
        }
        return new UsageResponse(start, end, usageService.usage(organizationId.longValue(), start, end));
    }

    // MongoDB holds dates as milliseconds, so a date outside that range cannot be queried.
    private static void requireStorable(Instant instant) {
        try {
            instant.toEpochMilli();
        } catch (ArithmeticException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The date is out of range");
        }
    }
}
