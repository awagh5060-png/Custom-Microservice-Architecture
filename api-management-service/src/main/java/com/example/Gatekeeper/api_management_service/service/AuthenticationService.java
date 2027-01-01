
package com.example.Gatekeeper.api_management_service.service;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.example.Gatekeeper.api_management_service.dto.requestDto.LoginRequestDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.LoginResponseDto;
import com.example.Gatekeeper.api_management_service.entity.ManagementUser;
import com.example.Gatekeeper.api_management_service.entity.OrganizationStatus;
import com.example.Gatekeeper.api_management_service.repository.ManagementUserRepository;

@Service
public class AuthenticationService {

    private final ManagementUserRepository managementUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long expiresInSeconds;

    public AuthenticationService(
            ManagementUserRepository managementUserRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${jwt.expires-in-seconds}") long expiresInSeconds) {

        this.managementUserRepository = managementUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.expiresInSeconds = expiresInSeconds;
    }

    public LoginResponseDto login(LoginRequestDto loginRequest) {

        // 1. Find user by username
        ManagementUser user = managementUserRepository
                .findByUsername(loginRequest.getUsername())
                .orElseThrow(() ->
                        new RuntimeException("Invalid credentials"));

        // 2. Check user enabled status and password
        if (!user.isEnabled() ||
                !passwordEncoder.matches(
                        loginRequest.getPassword(),
                        user.getPasswordHash())) {

            throw new RuntimeException("Invalid credentials");
        }

        // 3. Check organization status
        if (user.getOrganization() == null ||
                user.getOrganization().getStatus() != OrganizationStatus.ACTIVE) {

            throw new RuntimeException("Organization is not active");
        }

        // 4. Prepare JWT claims
        Instant now = Instant.now();

        String role = user.getRole().getName();
        Long organizationId = user.getOrganization().getId();

        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
                .issuer("gatekeeper-api-management")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(expiresInSeconds))
                .subject(user.getUsername())
                .claim("role", role);

        if (organizationId != null) {
            claimsBuilder.claim("organizationId", organizationId);
        }

        JwtClaimsSet claims = claimsBuilder.build();

        // 5. Generate JWT token
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        String token = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();

        // 6. Return login response
        return new LoginResponseDto(
                token,
                "Bearer",
                expiresInSeconds,
                role,
                organizationId
        );
    }
}
