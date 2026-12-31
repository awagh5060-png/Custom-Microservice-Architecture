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

import com.example.Gatekeeper.api_management_service.entity.AuditRecord;
import com.example.Gatekeeper.api_management_service.repository.AuditRecordRepository;
import com.example.Gatekeeper.api_management_service.repository.OrganizationRepository;

// @Transactional rolls every test back, so nothing is left in the database.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrganizationApiTests {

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

	private String body(String name, String slug) {
		return "{\"name\":\"" + name + "\",\"slug\":\"" + slug + "\"}";
	}

	private Long create(String suffix) throws Exception {
		send(post(URL), body("name-" + suffix + unique, "slug-" + suffix + unique))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("PENDING"));
		return organizationRepository.findAll().stream()
				.filter(o -> o.getSlug().equals("slug-" + suffix + unique))
				.findFirst().orElseThrow().getId();
	}

	private void changeStatus(Long id, String newStatus, int expected) throws Exception {
		send(patch(URL + "/" + id + "/status"), "{\"status\":\"" + newStatus + "\"}")
				.andExpect(status().is(expected));
	}

	@Test
	void duplicateNameOrSlugReturns409() throws Exception {
		create("a");
		send(post(URL), body("NAME-A" + unique, "other-" + unique)).andExpect(status().isConflict());
		send(post(URL), body("other-" + unique, "SLUG-A" + unique)).andExpect(status().isConflict());
	}

	@Test
	void readAndUpdate() throws Exception {
		Long id = create("a");
		create("b");

		send(get(URL), null).andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + id + ")]").exists());
		send(get(URL + "/" + id), null).andExpect(jsonPath("$.name").value("name-a" + unique));

		// keeping its own name and slug is not a duplicate
		send(put(URL + "/" + id), body("name-a" + unique, "slug-a" + unique)).andExpect(status().isOk());
		send(put(URL + "/" + id), body("renamed-" + unique, "slug-a" + unique))
				.andExpect(jsonPath("$.name").value("renamed-" + unique));
		send(put(URL + "/" + id), body("name-b" + unique, "slug-a" + unique)).andExpect(status().isConflict());
		send(put(URL + "/" + id), body("renamed-" + unique, "slug-b" + unique)).andExpect(status().isConflict());
	}

	@Test
	void onlyAllowedStatusChangesSucceed() throws Exception {
		Long id = create("a");

		changeStatus(id, "SUSPENDED", 409);
		changeStatus(id, "ACTIVE", 200);
		changeStatus(id, "PENDING", 409);
		changeStatus(id, "SUSPENDED", 200);
		changeStatus(id, "ACTIVE", 200);
		changeStatus(id, "DEACTIVATED", 409);
		changeStatus(id, "NOPE", 400);
	}

	@Test
	void deleteIsSoftAndHidesTheOrganization() throws Exception {
		Long id = create("a");

		send(delete(URL + "/" + id), null).andExpect(status().isNoContent());

		send(get(URL + "/" + id), null).andExpect(status().isNotFound());
		send(get(URL), null).andExpect(jsonPath("$[?(@.id == " + id + ")]").doesNotExist());
		send(delete(URL + "/" + id), null).andExpect(status().isNotFound());
		changeStatus(id, "ACTIVE", 404);
		send(post(URL), body("name-a" + unique, "new-" + unique)).andExpect(status().isConflict());
		assertEquals(true, organizationRepository.findById(id).orElseThrow().getDeletedAt() != null);
	}

	@Test
	void everyChangeIsAudited() throws Exception {
		Long id = create("a");
		send(put(URL + "/" + id), body("renamed-" + unique, "slug-a" + unique));
		changeStatus(id, "ACTIVE", 200);
		send(delete(URL + "/" + id), null);

		List<AuditRecord> records = auditRecordRepository.findAll().stream()
				.filter(r -> r.getResourceId().equals(id.toString()))
				.toList();
		assertEquals(4, records.size());
		assertEquals("test-admin", records.get(0).getActor());
	}
}
