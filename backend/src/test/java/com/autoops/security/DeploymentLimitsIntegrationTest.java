package com.autoops.security;

import com.autoops.monitoring.HttpProbe;
import com.autoops.monitoring.MonitoringScheduler;
import com.autoops.monitoring.RetentionJob;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:deployment-limits;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.auth.rate.login-limit=2",
        "app.auth.rate.registration-limit=2",
        "app.auth.rate.trusted-proxy=10.2.3.4",
        "app.monitor.max-resources=2",
        "app.monitor.max-active=1"
})
@AutoConfigureMockMvc
@Sql(scripts = {"/db/migration/V17__add_beta_invitations.sql", "/db/migration/V18__add_organizations.sql", "/db/migration/V19__service_catalog.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class DeploymentLimitsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @MockitoBean HttpProbe probe;
    @MockitoBean MonitoringScheduler scheduler;

    @Test
    void rateLimitsAuthIndependentlyBeforePasswordVerificationAndIgnoresUntrustedHeaders() throws Exception {
        String client = "192.0.2.20";
        for (String forwarded : List.of("203.0.113.11", "203.0.113.12")) {
            mvc.perform(auth("/login", client, "unknown").header("X-Real-IP", forwarded))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(auth("/login", client, "unknown").header("X-Real-IP", "203.0.113.13"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"));

        mvc.perform(auth("/login", "192.0.2.21", "unknown")).andExpect(status().isUnauthorized());
        mvc.perform(auth("/register", client, "attempt-registration-1")).andExpect(status().isOk());
        mvc.perform(auth("/register", client, "attempt-registration-2")).andExpect(status().isOk());
        mvc.perform(auth("/register", client, "attempt-registration-3"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "600"));
    }

    @Test
    void trustedProxyUsesClientAddressAndConcurrentAttemptsShareOneWindow() throws Exception {
        String proxy = "10.2.3.4";
        try (var executor = Executors.newFixedThreadPool(3)) {
            var tasks = java.util.stream.IntStream.range(0, 3)
                    .<java.util.concurrent.Callable<Integer>>mapToObj(index -> () ->
                            mvc.perform(auth("/login", proxy, "unknown").header("X-Real-IP", "192.0.2.51"))
                                    .andReturn().getResponse().getStatus())
                    .toList();
            var results = executor.invokeAll(tasks);
            assertThat(List.of(results.get(0).get(), results.get(1).get(), results.get(2).get()))
                    .containsExactlyInAnyOrder(401, 401, 429);
        }
        mvc.perform(auth("/login", proxy, "unknown").header("X-Real-IP", "192.0.2.52"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentCreatesCannotExceedActiveQuotaAndPausingReleasesOnlyAnActiveSlot() throws Exception {
        String bearer = bearer("quota-user", "192.0.2.30");
        String other = bearer("quota-other-user", "192.0.2.31");

        mvc.perform(create(bearer, 29)).andExpect(status().isBadRequest());
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> mvc.perform(create(bearer, 30)).andReturn());
            var second = executor.submit(() -> mvc.perform(create(bearer, 30)).andReturn());
            var results = List.of(first.get(), second.get());
            assertThat(results.stream().map(result -> result.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 409);
            var created = results.stream().filter(result -> result.getResponse().getStatus() == 200)
                    .findFirst().orElseThrow();
            String firstId = json.readTree(created.getResponse().getContentAsString()).at("/data/id").asText();
            mvc.perform(create(other, 30)).andExpect(status().isOk());
            mvc.perform(patch("/api/resources/{id}/disable", firstId).header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isOk());
            var replacement = mvc.perform(create(bearer, 30)).andExpect(status().isOk()).andReturn();
            String replacementId = json.readTree(replacement.getResponse().getContentAsString()).at("/data/id").asText();
            mvc.perform(patch("/api/resources/{id}/enable", firstId).header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isConflict());
            mvc.perform(patch("/api/resources/{id}/disable", replacementId).header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isOk());
            mvc.perform(create(bearer, 30)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("This account can register up to 2 resources"));
            mvc.perform(patch("/api/resources/{id}/enable", firstId).header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void retentionDeletesOldestBatchAndKeepsFreshData() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UUID resourceId = UUID.randomUUID();
        UUID oldest = insertMetric(resourceId, now.minusDays(32));
        UUID older = insertMetric(resourceId, now.minusDays(31));
        UUID recent = insertMetric(resourceId, now.minusDays(29));
        jdbc.update("INSERT INTO auth_rate_windows (bucket, attempts, expires_at) VALUES ('expired-test', 1, ?)",
                now.minusHours(2));

        jdbc.execute("CREATE TABLE catalog_samples (id UUID PRIMARY KEY, sampled_at TIMESTAMP WITH TIME ZONE)");
        UUID oldCatalogSample = UUID.randomUUID();
        UUID recentCatalogSample = UUID.randomUUID();
        jdbc.update("INSERT INTO catalog_samples VALUES (?, ?), (?, ?)",
                oldCatalogSample, now.minusDays(31), recentCatalogSample, now.minusDays(29));

        new RetentionJob(jdbc, Duration.ofDays(30), 1, 1).prune();

        assertThat(jdbc.queryForList("SELECT id FROM catalog_samples", UUID.class)).containsExactly(recentCatalogSample);

        assertThat(jdbc.queryForList("SELECT id FROM metrics WHERE resource_id = ?", UUID.class, resourceId))
                .containsExactlyInAnyOrder(older, recent).doesNotContain(oldest);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM auth_rate_windows WHERE bucket = 'expired-test'", Long.class))
                .isZero();
    }

    private UUID insertMetric(UUID resourceId, OffsetDateTime timestamp) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO metrics (id, resource_id, metric_type, created_at) VALUES (?, ?, 'UPTIME', ?)",
                id, resourceId, timestamp);
        return id;
    }

    private String bearer(String username, String ip) throws Exception {
        MvcResult registered = mvc.perform(auth("/register", ip, username)).andExpect(status().isOk()).andReturn();
        return "Bearer " + json.readTree(registered.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private MockHttpServletRequestBuilder auth(String path, String remoteAddress, String username) {
        String code = path.equals("/register") ? TestInvitations.issue(jdbc, username) : "";
        return post("/api/auth" + path).header(SecurityConfig.BROWSER_AUTH_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"test-only-password","invitationCode":"%s"}
                        """.formatted(username, code))
                .with(request -> {
                    request.setRemoteAddr(remoteAddress);
                    return request;
                });
    }

    private MockHttpServletRequestBuilder create(String bearer, int interval) {
        return post("/api/resources").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"resourceName":"Quota fixture","resourceType":"WEBSITE",
                         "resourceUrl":"https://example.com","monitoringFrequency":%d}
                        """.formatted(interval));
    }
}
