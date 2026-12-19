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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.net.HttpCookie;
import java.time.Instant;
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
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class AuthFlowIntegrationTest {
    private static final String PASSWORD = "test-password-123";
    private static final String COOKIE_NAME = "autoops_refresh";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ResourceRepository resources;
    @Autowired DashboardRepository dashboards;
    @Autowired MetricRepository metrics;
    @Autowired UserRepository users;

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
        var response = mvc.perform(authPost("/register").contentType(MediaType.APPLICATION_JSON).content(credentials(username)))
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
