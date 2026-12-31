package com.example.Gatekeeper.api_management_service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.example.Gatekeeper.api_management_service.repository.AuditRecordRepository;
import com.example.Gatekeeper.api_management_service.repository.OrganizationRepository;

// @Transactional rolls every test back, so nothing is left in the database.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantAdminApiTests {

	private static final String URL = "/api/platform/organizations";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private OrganizationRepository organizationRepository;
	@Autowired
	private AuditRecordRepository auditRecordRepository;

	private final String unique = UUID.randomUUID().toString();

	private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return mockMvc.perform(request.with(user("test-admin").roles("PLATFORM_ADMIN")));
	}

	private String body(String username, String password) {
		return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
	}

	private Long createOrganization(String suffix) throws Exception {
		String slug = "slug-" + suffix + unique;
		send(post(URL), "{\"name\":\"name-" + suffix + unique + "\",\"slug\":\"" + slug + "\"}")
				.andExpect(status().isCreated());
		return organizationRepository.findAll().stream()
				.filter(o -> o.getSlug().equals(slug))
				.findFirst().orElseThrow().getId();
	}

	private String admin(Long organizationId) {
		return URL + "/" + organizationId + "/tenant-admin";
	}

	private void login(String username, String password, int expected) throws Exception {
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(username, password)))
				.andExpect(status().is(expected));
	}

	@Test
	void createReadUpdateDelete() throws Exception {
		Long id = createOrganization("a");
		send(patch(URL + "/" + id + "/status"), "{\"status\":\"ACTIVE\"}").andExpect(status().isOk());

		send(get(admin(id)), null).andExpect(status().isNotFound());

		send(post(admin(id)), body("admin-" + unique, "first-password"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.username").value("admin-" + unique))
				.andExpect(jsonPath("$.organizationId").value(id))
				.andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());
		login("admin-" + unique, "first-password", 200);

		send(get(admin(id)), null).andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("admin-" + unique));

		send(put(admin(id)), body("renamed-" + unique, "second-password"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("renamed-" + unique));
		login("renamed-" + unique, "second-password", 200);
		login("renamed-" + unique, "first-password", 401);

		send(delete(admin(id)), null).andExpect(status().isNoContent());
		send(get(admin(id)), null).andExpect(status().isNotFound());
		login("renamed-" + unique, "second-password", 401);

		// the organization can get a new admin afterwards
		send(post(admin(id)), body("admin-" + unique, "third-password")).andExpect(status().isCreated());

		assertEquals(4, auditRecordRepository.findAll().stream()
				.filter(r -> "TENANT_ADMIN".equals(r.getResourceType())
						&& r.getOrganization().getId().equals(id))
				.count());
	}

	@Test
	void conflictsReturn409() throws Exception {
		Long a = createOrganization("a");
		Long b = createOrganization("b");

		send(post(admin(a)), body("admin-a" + unique, "a-password")).andExpect(status().isCreated());
		send(post(admin(a)), body("second-" + unique, "a-password")).andExpect(status().isConflict());
		send(post(admin(b)), body("ADMIN-A" + unique, "b-password")).andExpect(status().isConflict());

		send(post(admin(b)), body("admin-b" + unique, "b-password")).andExpect(status().isCreated());
		send(put(admin(b)), body("admin-a" + unique, "b-password")).andExpect(status().isConflict());
		// keeping its own username is not a duplicate
		send(put(admin(b)), body("admin-b" + unique, "new-password")).andExpect(status().isOk());
	}

	@Test
	void missingOrDeactivatedOrganizationReturns404() throws Exception {
		send(post(admin(-1L)), body("admin-" + unique, "a-password")).andExpect(status().isNotFound());

		Long id = createOrganization("a");
		send(delete(URL + "/" + id), null).andExpect(status().isNoContent());
		send(post(admin(id)), body("admin-" + unique, "a-password")).andExpect(status().isNotFound());
		send(get(admin(id)), null).andExpect(status().isNotFound());
	}

	@Test
	void invalidBodyReturns400() throws Exception {
		Long id = createOrganization("a");

		send(post(admin(id)), body("", "a-password")).andExpect(status().isBadRequest());
		send(post(admin(id)), body("admin-" + unique, "short")).andExpect(status().isBadRequest());
		send(post(admin(id)), body("admin-" + unique, "x".repeat(73))).andExpect(status().isBadRequest());
	}

	@Test
	void onlyPlatformAdminsCanManageTenantAdmins() throws Exception {
		String url = admin(createOrganization("a"));
		String body = body("admin-" + unique, "a-password");

		for (MockHttpServletRequestBuilder request : List.of(get(url), delete(url),
				post(url).contentType(MediaType.APPLICATION_JSON).content(body),
				put(url).contentType(MediaType.APPLICATION_JSON).content(body))) {
			mockMvc.perform(request).andExpect(status().isUnauthorized());
			mockMvc.perform(request.with(user("tenant").roles("TENANT_ADMIN")))
					.andExpect(status().isForbidden());
		}
	}
}
