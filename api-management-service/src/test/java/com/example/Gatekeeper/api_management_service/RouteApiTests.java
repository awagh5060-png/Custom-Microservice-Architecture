package com.example.Gatekeeper.api_management_service;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.example.Gatekeeper.api_management_service.entity.Organization;
import com.example.Gatekeeper.api_management_service.entity.OrganizationStatus;
import com.example.Gatekeeper.api_management_service.repository.ApiRouteRepository;
import com.example.Gatekeeper.api_management_service.repository.OrganizationRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RouteApiTests {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private OrganizationRepository organizationRepository;
	@Autowired
	private ApiRouteRepository apiRouteRepository;

	private final String unique = UUID.randomUUID().toString();
	private Organization mine;
	private Organization other;

	@BeforeEach
	void createOrganizations() {
		mine = organization("mine-" + unique);
		other = organization("other-" + unique);
	}

	private Organization organization(String slug) {
		Organization organization = new Organization();
		organization.setName(slug);
		organization.setSlug(slug);
		organization.setStatus(OrganizationStatus.ACTIVE);
		organization.setCreatedAt(LocalDateTime.now());
		organization.setUpdatedAt(LocalDateTime.now());
		return organizationRepository.save(organization);
	}

	private ResultActions as(Organization organization, MockHttpServletRequestBuilder request, String body)
			throws Exception {
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return mockMvc.perform(request.with(jwt()
				.jwt(token -> token.claim("organizationId", organization.getId()))
				.authorities(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
	}

	private String route(String routeId, String path) {
		return """
				{"routeId":"%s","name":"Orders","pathPattern":"%s","targetBaseUrl":"http://localhost:9000",
				 "targetPathPrefix":"/internal","responseTimeoutMs":1000,"active":true,
				 "allowedMethods":["get","post"],
				 "headerRules":[{"direction":"request","action":"add","headerName":"X-Tenant","headerValue":"a"}]}
				""".formatted(routeId, path);
	}

	private String ownRoute() {
		return route("orders", "/" + mine.getSlug() + "/orders/**");
	}

	private Long createRoute() throws Exception {
		as(mine, post("/api/tenant/routes"), ownRoute()).andExpect(status().isCreated())
				.andExpect(jsonPath("$.configurationVersion").value(1))
				.andExpect(jsonPath("$.headerRules[0].id").isNumber())
				.andExpect(jsonPath("$.headerRules[0].direction").value("REQUEST"));
		return apiRouteRepository.findAllByOrganizationId(mine.getId()).get(0).getId();
	}

	@Test
	void routeLifecycleKeepsVersionsAndAudit() throws Exception {
		Long id = createRoute();

		as(mine, put("/api/tenant/routes/" + id), ownRoute()).andExpect(status().isOk())
				.andExpect(jsonPath("$.configurationVersion").value(2))
				.andExpect(jsonPath("$.headerRules[0].id").isNumber());
		as(mine, patch("/api/tenant/routes/" + id + "/status"), "{\"active\":false}")
				.andExpect(jsonPath("$.active").value(false));
		as(mine, delete("/api/tenant/routes/" + id), null).andExpect(status().isNoContent());
		as(mine, get("/api/tenant/routes/" + id), null).andExpect(status().isNotFound());

		// the same routeId can be used again and continues the history
		as(mine, post("/api/tenant/routes"), ownRoute()).andExpect(status().isCreated())
				.andExpect(jsonPath("$.configurationVersion").value(5));
		as(mine, get("/api/tenant/route-versions/orders"), null).andExpect(jsonPath("$.length()").value(5));
		as(mine, get("/api/tenant/audit-records"), null).andExpect(jsonPath("$.length()").value(5));
	}

	@Test
	void tenantsCannotSeeEachOthersRoutes() throws Exception {
		Long id = createRoute();

		as(other, get("/api/tenant/routes"), null).andExpect(jsonPath("$.length()").value(0));
		as(other, get("/api/tenant/routes/" + id), null).andExpect(status().isNotFound());
		as(other, delete("/api/tenant/routes/" + id), null).andExpect(status().isNotFound());
		as(other, post("/api/tenant/routes"), ownRoute()).andExpect(status().isBadRequest());
	}

	@Test
	void invalidRoutesAreRejected() throws Exception {
		as(mine, post("/api/tenant/routes"), route("a", "/elsewhere/**")).andExpect(status().isBadRequest());
		as(mine, post("/api/tenant/routes"), route("a", "/" + mine.getSlug() + "/{"))
				.andExpect(status().isBadRequest());
		as(mine, post("/api/tenant/routes"), ownRoute().replace("http://localhost:9000", "ftp://host"))
				.andExpect(status().isBadRequest());
		as(mine, post("/api/tenant/routes"), ownRoute().replace("X-Tenant", "Host"))
				.andExpect(status().isBadRequest());
		createRoute();
		as(mine, post("/api/tenant/routes"), ownRoute()).andExpect(status().isConflict());
	}

	@Test
	void suspendedOrganizationIsBlockedAndHiddenFromGateway() throws Exception {
		createRoute();
		String inFeed = "$[?(@.organizationId == " + mine.getId() + ")]";
		var gateway = jwt().authorities(new SimpleGrantedAuthority("ROLE_GATEWAY_SERVICE"));

		mockMvc.perform(get("/api/gateway/routes").with(gateway)).andExpect(jsonPath(inFeed).exists());
		mine.setStatus(OrganizationStatus.SUSPENDED);
		mockMvc.perform(get("/api/gateway/routes").with(gateway)).andExpect(jsonPath(inFeed).doesNotExist());
		as(mine, get("/api/tenant/routes"), null).andExpect(status().isForbidden());
		as(mine, get("/api/gateway/routes"), null).andExpect(status().isForbidden());
	}

	@Test
	void slugMustBePlainAndStaysWhileRoutesExist() throws Exception {
		createRoute();
		var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));

		for (String slug : new String[] { "{any}", "has space", "a/b", "*" }) {
			mockMvc.perform(post("/api/platform/organizations").with(admin).contentType(MediaType.APPLICATION_JSON)
					.content("{\"name\":\"n-" + unique + "\",\"slug\":\"" + slug + "\"}"))
					.andExpect(status().isBadRequest());
		}
		mockMvc.perform(put("/api/platform/organizations/" + mine.getId()).with(admin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"" + mine.getName() + "\",\"slug\":\"moved-" + unique + "\"}"))
				.andExpect(status().isConflict());
	}

	@Test
	void tenantRenamesOwnOrganization() throws Exception {
		as(mine, put("/api/tenant/organization"), "{\"name\":\"renamed-" + unique + "\"}")
				.andExpect(status().isOk()).andExpect(jsonPath("$.slug").value(mine.getSlug()));
		as(mine, put("/api/tenant/organization"), "{\"name\":\"" + other.getName() + "\"}")
				.andExpect(status().isConflict());
		as(mine, get("/api/tenant/organization"), null).andExpect(jsonPath("$.name").value("renamed-" + unique));
	}
}
