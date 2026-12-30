
package com.example.Gatekeeper.api_management_service.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class HealthService {

    private final JdbcTemplate jdbcTemplate;

    public HealthService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String getHealth() {

        try {
            Integer result = jdbcTemplate.queryForObject(
                "SELECT 1",
                Integer.class
            );

            return Integer.valueOf(1).equals(result) ? "Up" : "Down";

        } catch (Exception e) {
            return "Down";
        }
    }
}
