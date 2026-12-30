package com.example.Gatekeeper.smart_gateway_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable()) // Disable CSRF protection for simplicity
          .authorizeHttpRequests(auth -> auth
                .requestMatchers("/health").permitAll() // Allow access to /health endpoint without authentication
                .anyRequest().authenticated() // Require authentication for all other endpoints
            );
            
            return http.build(); // Require authentication for all other endpoints
    }
    
}
