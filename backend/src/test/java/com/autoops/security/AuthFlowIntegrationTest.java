package com.autoops.security;

import com.autoops.constants.DashboardStatus;
import com.autoops.constants.DashboardType;
import com.autoops.entity.DashboardEntity;
import com.autoops.entity.MetricEntity;
import com.autoops.repository.DashboardRepository;
import com.autoops.repository.MetricRepository;
import com.autoops.repository.ResourceRepository;
import com.autoops.repository.UserRepository;
import com.autoops.test.TestFixtures;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.net.HttpCookie;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:auth-integration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.auth.rate.registration-limit=30"
})
@AutoConfigureMockMvc
@Sql(scripts = {"/db/migration/V17__add_beta_invitations.sql", "/db/migration/V18__add_organizations.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class AuthFlowIntegrationTest {
    private static final String PASSWORD = "test-password-123";
    private static final String COOKIE_NAME = "autoops_refresh";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ResourceRepository resources;
    @Autowired DashboardRepository dashboards;
    @Autowired MetricRepository metrics;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;

    @Test
    void rotatesRefreshCookieOnlyOnceAndRevokesAccessOnLogout() throws Exception {
        var account = register();
        mvc.perform(get("/api/resources")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/resources").header(HttpHeaders.AUTHORIZATION, account.bearer()))
                .andExpect(status().isOk());

        Callable<MvcResult> refresh = () -> mvc.perform(authPost("/refresh").cookie(account.refresh())).andReturn();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(refresh);
            var second = executor.submit(refresh);
            var results = java.util.List.of(first.get(), second.get());
            assertThat(results.stream().map(result -> result.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 401);
            var successful = results.stream().filter(result -> result.getResponse().getStatus() == 200)
                    .findFirst().orElseThrow();
            var next = readSession(successful);
            assertThat(next.refresh().getValue()).isNotEqualTo(account.refresh().getValue());

            mvc.perform(post("/api/auth/logout").cookie(next.refresh())).andExpect(status().isNotFound());
            mvc.perform(authPost("/logout").cookie(next.refresh()))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
            mvc.perform(get("/api/resources").header(HttpHeaders.AUTHORIZATION, next.bearer()))
                    .andExpect(status().isUnauthorized());
            mvc.perform(authPost("/refresh").cookie(next.refresh())).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void deniesCrossAccountReadsAndWritesBeforeDashboardFailureHandling() throws Exception {
        var owner = register();
        var other = register();
        Long ownerId = users.findByUsername(owner.username()).orElseThrow().getId();
        var resource = resources.save(TestFixtures.sampleWebsiteResource(UUID.randomUUID(), ownerId));
        var dashboard = new DashboardEntity();
        dashboard.setUserId(ownerId);
        dashboard.setResourceId(resource.getId());
        dashboard.setDashboardName("Owner dashboard");
        dashboard.setDashboardType(DashboardType.WEBSITE_MONITORING);
        dashboard.setStatus(DashboardStatus.ACTIVE);
        dashboards.save(dashboard);
        var resourcePath = "/api/resources/" + resource.getId();
        var metricsPath = "/api/metrics/resource/" + resource.getId();
        var dashboardPath = "/api/dashboards/" + dashboard.getId();

        mvc.perform(get(resourcePath).header(HttpHeaders.AUTHORIZATION, owner.bearer())).andExpect(status().isOk());
        Instant now = Instant.now();
        saveMetric(resource.getId(), "LATENCY", 12, now.minusSeconds(20));
        saveMetric(resource.getId(), "LATENCY", 25, now.minusSeconds(10));
        saveMetric(resource.getId(), "AVAILABILITY", 100, now);
        mvc.perform(get(metricsPath + "/series").param("metricType", "LATENCY").param("limit", "1")
                        .header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].metricType").value("LATENCY"))
                .andExpect(jsonPath("$.data[0].metricValue").value(25.0));
        mvc.perform(get(metricsPath + "/series").param("metricType", "LATENCY").param("limit", "121")
                        .header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isBadRequest());
        for (var request : java.util.List.of(get(resourcePath), delete(resourcePath),
                patch(resourcePath + "/disable"), get(metricsPath), get(metricsPath + "/summary"),
                get(metricsPath + "/quality"), get(metricsPath + "/series").param("metricType", "LATENCY"),
                get(dashboardPath + "/widgets"),
                post(dashboardPath + "/regenerate"), post("/api/dashboards/generate/" + resource.getId()),
                post("/api/alerts").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("resourceId", resource.getId(),
                                "ruleName", "private rule", "operator", "GT", "threshold", 1, "metricType", "LATENCY"))))) {
            mvc.perform(request.header(HttpHeaders.AUTHORIZATION, other.bearer()))
                    .andExpect(status().isForbidden());
        }
        assertThat(dashboards.findById(dashboard.getId()).orElseThrow().getStatus()).isEqualTo(DashboardStatus.ACTIVE);
    }

    @Test
    void ignoresClientRoleAndRejectsDisabledAccountsAcrossLoginRefreshAndBearer() throws Exception {
        var account = register();
        mvc.perform(get("/actuator/prometheus").header(HttpHeaders.AUTHORIZATION, account.bearer()))
                .andExpect(status().isForbidden());
        var user = users.findByUsername(account.username()).orElseThrow();
        assertThat(user.getRoles()).isEqualTo("ROLE_USER");
        user.setEnabled(false);
        users.save(user);

        mvc.perform(authPost("/login").contentType(MediaType.APPLICATION_JSON).content(credentials(account.username())))
                .andExpect(status().isUnauthorized());
        mvc.perform(authPost("/refresh").cookie(account.refresh())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/resources").header(HttpHeaders.AUTHORIZATION, account.bearer()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void betaRequiresAnUnexpiredInvitationForTheExactUsername() throws Exception {
        String username = "invite-" + UUID.randomUUID();
        String code = TestInvitations.issue(jdbc, username);
        String expired = TestInvitations.issue(jdbc, username, OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));

        mvc.perform(get("/api/billing/plans")).andExpect(status().isUnauthorized());
        mvc.perform(registration(username, null)).andExpect(status().isForbidden());
        mvc.perform(registration(username, expired)).andExpect(status().isForbidden());
        mvc.perform(registration(username + "-other", code)).andExpect(status().isForbidden());

        var session = readSession(mvc.perform(registration(username, code)).andExpect(status().isOk()).andReturn());
        mvc.perform(get("/api/billing/plans").header(HttpHeaders.AUTHORIZATION, session.bearer()))
                .andExpect(status().isOk());
        mvc.perform(registration(username, code)).andExpect(status().isForbidden());
    }

    @Test
    void onlyOneConcurrentRequestCanRedeemAnInvitation() throws Exception {
        String username = "concurrent-invite-" + UUID.randomUUID();
        String code = TestInvitations.issue(jdbc, username);

        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> claim = () -> mvc.perform(registration(username, code)).andReturn().getResponse().getStatus();
            var results = executor.invokeAll(java.util.List.of(claim, claim));
            assertThat(java.util.List.of(results.get(0).get(), results.get(1).get()))
                    .containsExactlyInAnyOrder(200, 403);
        }
    }

    private MockHttpServletRequestBuilder registration(String username, String code) throws Exception {
        var payload = json.readTree(credentials(username)).deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode) payload).put("invitationCode", code);
        return authPost("/register").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(payload));
    }

    @Test
    void organizationRolesScopeMonitorHistoryAndRevokeAccess() throws Exception {
        var owner = register();
        var admin = register();
        var engineer = register();
        var viewer = register();
        var outsider = register();
        String orgId = createOrganization(owner, "Reliability team");
        String outsideId = createOrganization(outsider, "Other team");
        String org = "/api/v1/organizations/" + orgId;
        long ownerId = users.findByUsername(owner.username()).orElseThrow().getId();
        long adminId = users.findByUsername(admin.username()).orElseThrow().getId();
        long engineerId = users.findByUsername(engineer.username()).orElseThrow().getId();
        long viewerId = users.findByUsername(viewer.username()).orElseThrow().getId();
        var ownerMonitor = resources.save(TestFixtures.sampleWebsiteResource(UUID.randomUUID(), ownerId));
        var engineerMonitor = resources.save(TestFixtures.sampleWebsiteResource(UUID.randomUUID(), engineerId));
        String ownerShare = org + "/monitors/" + ownerMonitor.getId();
        String engineerShare = org + "/monitors/" + engineerMonitor.getId();

        mvc.perform(get("/api/v1/organizations")).andExpect(status().isUnauthorized());
        mvc.perform(get(org).header(HttpHeaders.AUTHORIZATION, outsider.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/organizations").header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[?(@.id == '" + orgId + "')]").isEmpty());
        mvc.perform(memberPost(org, outsider, outsider.username(), "VIEWER")).andExpect(status().isNotFound());
        mvc.perform(memberPost(org, owner, admin.username(), "ADMIN")).andExpect(status().isOk());
        mvc.perform(memberPost(org, admin, engineer.username(), "ADMIN")).andExpect(status().isForbidden());
        mvc.perform(memberPost(org, admin, engineer.username(), "ENGINEER")).andExpect(status().isOk());
        mvc.perform(memberPost(org, admin, viewer.username(), "VIEWER")).andExpect(status().isOk());
        mvc.perform(memberPost(org, viewer, outsider.username(), "VIEWER")).andExpect(status().isForbidden());
        mvc.perform(memberPost(org, owner, outsider.username(), "OWNER")).andExpect(status().isForbidden());
        mvc.perform(delete(org + "/members/" + ownerId).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(delete(org + "/members/" + adminId).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(put(ownerShare).header(HttpHeaders.AUTHORIZATION, engineer.bearer())).andExpect(status().isNotFound());
        mvc.perform(put(ownerShare).header(HttpHeaders.AUTHORIZATION, viewer.bearer())).andExpect(status().isForbidden());
        mvc.perform(put(ownerShare).header(HttpHeaders.AUTHORIZATION, owner.bearer())).andExpect(status().isOk());
        mvc.perform(put(engineerShare).header(HttpHeaders.AUTHORIZATION, engineer.bearer())).andExpect(status().isOk());
        mvc.perform(put(engineerShare).header(HttpHeaders.AUTHORIZATION, engineer.bearer())).andExpect(status().isOk());
        mvc.perform(delete(ownerShare).header(HttpHeaders.AUTHORIZATION, engineer.bearer()))
                .andExpect(status().isForbidden());

        Instant now = Instant.now();
        saveMetric(ownerMonitor.getId(), "AVAILABILITY", 100, now.minusSeconds(60));
        mvc.perform(get(org).header(HttpHeaders.AUTHORIZATION, viewer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organization.role").value("VIEWER"))
                .andExpect(jsonPath("$.data.monitors.length()").value(2))
                .andExpect(jsonPath("$.data.monitors[0].resourceUrl").doesNotExist());
        mvc.perform(get(ownerShare + "/history").param("from", now.minusSeconds(300).toString())
                        .param("to", now.toString()).header(HttpHeaders.AUTHORIZATION, viewer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.points[0].average").value(100.0));
        mvc.perform(get("/api/v1/organizations/" + outsideId + "/monitors/" + ownerMonitor.getId() + "/history")
                        .param("from", now.minusSeconds(300).toString()).param("to", now.toString())
                        .header(HttpHeaders.AUTHORIZATION, outsider.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/resources/" + ownerMonitor.getId()).header(HttpHeaders.AUTHORIZATION, viewer.bearer()))
                .andExpect(status().isForbidden());

        mvc.perform(patch(org + "/members/" + engineerId).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete(engineerShare).header(HttpHeaders.AUTHORIZATION, engineer.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(delete(org + "/members/" + engineerId).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk());
        mvc.perform(get(org).header(HttpHeaders.AUTHORIZATION, engineer.bearer())).andExpect(status().isNotFound());
        mvc.perform(get(org).header(HttpHeaders.AUTHORIZATION, viewer.bearer()))
                .andExpect(jsonPath("$.data.monitors.length()").value(1));
        mvc.perform(get("/api/resources/" + engineerMonitor.getId()).header(HttpHeaders.AUTHORIZATION, engineer.bearer()))
                .andExpect(status().isOk());
        mvc.perform(delete(org + "/members/" + viewerId).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk());
        mvc.perform(get(ownerShare + "/history").param("from", now.minusSeconds(300).toString())
                        .param("to", now.toString()).header(HttpHeaders.AUTHORIZATION, viewer.bearer()))
                .andExpect(status().isNotFound());
    }

    private String createOrganization(Session session, String name) throws Exception {
        var result = mvc.perform(post("/api/v1/organizations").header(HttpHeaders.AUTHORIZATION, session.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(java.util.Map.of("name", name))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).at("/data/id").asText();
    }

    private MockHttpServletRequestBuilder memberPost(String organization, Session session, String username, String role) throws Exception {
        return post(organization + "/members").header(HttpHeaders.AUTHORIZATION, session.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("username", username, "role", role)));
    }

    private void saveMetric(UUID resourceId, String type, double value, Instant time) {
        var metric = new MetricEntity();
        metric.setResourceId(resourceId);
        metric.setMetricType(type);
        metric.setMetricValue(value);
        metric.setCreatedAt(time);
        metrics.save(metric);
    }

    private Session register() throws Exception {
        String username = "auth-test-" + UUID.randomUUID();
        var response = mvc.perform(registration(username, TestInvitations.issue(jdbc, username)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("SameSite=Strict")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Secure")))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();
        return readSession(response);
    }

    private String credentials(String username) throws Exception {
        return json.writeValueAsString(java.util.Map.of("username", username, "password", PASSWORD, "roles", "ROLE_OPS"));
    }

    private Session readSession(MvcResult result) throws Exception {
        var body = json.readTree(result.getResponse().getContentAsString());
        var refresh = HttpCookie.parse(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).getFirst();
        return new Session(body.get("username").asText(), "Bearer " + body.get("accessToken").asText(),
                new Cookie(COOKIE_NAME, refresh.getValue()));
    }

    private static MockHttpServletRequestBuilder authPost(String path) {
        return post("/api/auth" + path).header(SecurityConfig.BROWSER_AUTH_HEADER, "1");
    }

    private record Session(String username, String bearer, Cookie refresh) {}
}
