package com.example.Gatekeeper.api_management_service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.example.Gatekeeper.api_management_service.dto.requestDto.LoginRequestDto;
import com.example.Gatekeeper.api_management_service.dto.responceDto.LoginResponseDto;
import com.example.Gatekeeper.api_management_service.entity.ManagementUser;
import com.example.Gatekeeper.api_management_service.entity.Organization;
import com.example.Gatekeeper.api_management_service.entity.OrganizationStatus;
import com.example.Gatekeeper.api_management_service.entity.Role;
import com.example.Gatekeeper.api_management_service.repository.ManagementUserRepository;
import com.example.Gatekeeper.api_management_service.service.AuthenticationService;

class AuthenticationServiceTests {

	private LoginResponseDto login(String roleName, Organization organization) {
		ManagementUserRepository repository = mock(ManagementUserRepository.class);
		PasswordEncoder passwords = mock(PasswordEncoder.class);
		JwtEncoder jwts = mock(JwtEncoder.class);
		Jwt jwt = mock(Jwt.class);

		ManagementUser user = new ManagementUser(1L, organization, new Role(1L, roleName),
				"user", "hash", true, null, null);
		when(repository.findByUsername("user")).thenReturn(Optional.of(user));
		when(passwords.matches("pw", "hash")).thenReturn(true);
		when(jwt.getTokenValue()).thenReturn("token");
		when(jwts.encode(any())).thenReturn(jwt);

		return new AuthenticationService(repository, passwords, jwts, 3600)
				.login(new LoginRequestDto("user", "pw"));
	}

	@Test
	void platformAccountsLogInWithoutOrganization() {
		assertNull(login("PLATFORM_ADMIN", null).getOrganizationId());
		assertNull(login("GATEWAY_SERVICE", null).getOrganizationId());
	}

	@Test
	void tenantAdminWithoutOrganizationIsRejected() {
		ResponseStatusException e = assertThrows(ResponseStatusException.class,
				() -> login("TENANT_ADMIN", null));
		assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
	}

	@Test
	void inactiveOrganizationIsRejected() {
		Organization organization = new Organization(7L, "o", "o", OrganizationStatus.SUSPENDED, null, null, null);
		ResponseStatusException e = assertThrows(ResponseStatusException.class,
				() -> login("TENANT_ADMIN", organization));
		assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
	}
}
