package com.autoops.monitoring;

import com.autoops.security.JwtUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named="ENGINE_TEST_DB",matches="jdbc:postgresql://.+")
@SpringBootTest(properties={"app.engine.workers=0","app.engine.failures=2","app.engine.recovery=2",
        "app.catalog.enabled=false","app.monitor.egress-proxy=http://127.0.0.1:1"})
@AutoConfigureMockMvc
class DurableEngineTest {
    private static final String SCHEMA="engine_"+UUID.randomUUID().toString().replace("-","");
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",()->System.getenv("ENGINE_TEST_DB")+"?currentSchema="+SCHEMA);
        registry.add("spring.flyway.schemas",()->SCHEMA);
    }
    @Autowired JdbcTemplate db;
    @Autowired CheckQueue queue;
    @Autowired CheckResults results;
    @Autowired MockMvc mvc;
    @Autowired JwtUtils jwt;

    private record Tenant(UUID id,String token,long user) {}

    private Tenant tenant() {
        var id=UUID.randomUUID();
        var session=UUID.randomUUID();
        long user=db.queryForObject("""
                INSERT INTO users(username,password,roles,session_id) VALUES (?,'disabled','ROLE_USER',?) RETURNING id
                """,Long.class,id.toString(),session);
        db.update("INSERT INTO organizations(id,name,personal_owner_id) VALUES (?,'Private',?)",id,user);
        db.update("INSERT INTO organization_memberships VALUES (?,?,'OWNER')",id,user);
        return new Tenant(id,"Bearer "+jwt.generateToken(id.toString(),session,Instant.now().plusSeconds(300)),user);
    }

    private UUID monitor(Tenant tenant) {
        var id=UUID.randomUUID();
        db.update("""
                INSERT INTO resources(id,user_id,resource_name,resource_type,resource_url,status,monitoring_frequency)
                VALUES (?,?,'Fixture','WEBSITE','https://fixture.autoops.test/','ACTIVE',60)
                """,id,tenant.user());
        return id;
    }

    private HttpProbe.ProbeResult reply(int status) {
        return new HttpProbe.ProbeResult(status,34,status==200,null,Instant.now(),"");
    }

    private void due(UUID id) {
        db.update("UPDATE monitor_jobs SET due_at=now() WHERE resource_id=?",id);
    }

    private void run(UUID id,int status,String expected) {
        due(id);
        var lease=queue.claim();
        assertThat(lease.resource().getId()).isEqualTo(id);
        assertThat(results.accept(lease,reply(status))).isTrue();
        assertThat(db.queryForObject("SELECT health FROM monitor_jobs WHERE resource_id=?",String.class,id)).isEqualTo(expected);
    }

    @Test
    void competingWorkersFenceExpiredDuplicateAndPausedLeases() throws Exception {
        var team=tenant();
        var second=tenant();
        db.update("UPDATE monitor_budgets SET concurrency_limit=1,minute_limit=2 WHERE organization_id=?",team.id());
        var one=monitor(team);
        var two=monitor(team);
        var three=monitor(second);
        List<CheckQueue.Lease> leases=new ArrayList<>();
        try (var pool=Executors.newFixedThreadPool(8)) {
            var gate=new CyclicBarrier(8);
            List<Future<CheckQueue.Lease>> futures=new ArrayList<>();
            for (int i=0;i<8;i++) futures.add(pool.submit(()->{ gate.await();return queue.claim(); }));
            for (var f:futures) Optional.ofNullable(f.get()).ifPresent(leases::add);
        }
        assertThat(leases).extracting(CheckQueue.Lease::org).containsExactlyInAnyOrder(team.id(),second.id());
        var lost=leases.stream().filter(l->l.org().equals(team.id())).findFirst().orElseThrow();
        var paused=leases.stream().filter(l->l.org().equals(second.id())).findFirst().orElseThrow();
        db.update("UPDATE resources SET status='INACTIVE' WHERE id=?",three);
        assertThat(results.accept(paused,reply(503))).isFalse();
        db.update("UPDATE monitor_jobs SET lease_until=now()-interval '1 second' WHERE lease_id=?",lost.token());
        db.update("UPDATE monitor_jobs SET due_at=now()-interval '2 minutes' WHERE lease_id=?",lost.token());
        var recovered=queue.claim();
        assertThat(recovered.resource().getId()).isEqualTo(lost.resource().getId());
        assertThat(results.accept(lost,reply(503))).isFalse();
        assertThat(results.accept(recovered,reply(200))).isTrue();
        assertThat(results.accept(recovered,reply(503))).isFalse();
        assertThat(queue.claim()).isNull();
        assertThat(db.queryForObject("SELECT count(*) FROM monitor_runs WHERE organization_id=?",Long.class,team.id())).isOne();
        db.update("UPDATE resources SET status='INACTIVE' WHERE id IN (?,?)",one,two);
    }

    @Test
    void infrastructureRetriesAndIncidentLifecycleAreScoped() throws Exception {
        var tenant=tenant();
        var other=tenant();
        var id=monitor(tenant);
        for (int retry : new int[]{1,2,0}) {
            run(id,0,"UNKNOWN");
            assertThat(db.queryForObject("SELECT retries FROM monitor_jobs WHERE resource_id=?",Integer.class,id)).isEqualTo(retry);
        }
        assertThat(db.queryForObject("SELECT count(*) FROM metrics WHERE resource_id=?",Long.class,id)).isZero();
        run(id,503,"DEGRADED");
        run(id,503,"UNAVAILABLE");
        run(id,500,"UNAVAILABLE");
        var incident=db.queryForObject("SELECT id FROM monitor_incidents WHERE resource_id=?",UUID.class,id);
        String org="/api/v1/organizations/"+tenant.id();
        String path=org+"/incidents/"+incident;
        for (String endpoint:List.of(org+"/overview",org+"/events",path+"/timeline")) {
            mvc.perform(get(endpoint).header("Authorization",other.token())).andExpect(status().isNotFound());
        }
        mvc.perform(get(org+"/overview")).andExpect(status().isUnauthorized());
        mvc.perform(get(org+"/overview").header("Authorization",tenant.token())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeIncidents").value(1))
                .andExpect(jsonPath("$.data.stats.checks").value(3))
                .andExpect(jsonPath("$.data.incidents[0].observations").value(3));
        mvc.perform(post(path+"/resolve").header("Authorization",other.token())).andExpect(status().isNotFound());
        db.update("UPDATE organization_memberships SET role='VIEWER' WHERE organization_id=?",tenant.id());
        mvc.perform(post(path+"/acknowledge").header("Authorization",tenant.token())).andExpect(status().isForbidden());
        mvc.perform(post(path+"/resolve").header("Authorization",tenant.token())).andExpect(status().isForbidden());
        db.update("UPDATE organization_memberships SET role='OWNER' WHERE organization_id=?",tenant.id());
        mvc.perform(post(path+"/acknowledge").header("Authorization",tenant.token())).andExpect(status().isOk());
        run(id,200,"DEGRADED");
        run(id,200,"HEALTHY");
        db.update("UPDATE monitor_jobs SET due_at=now()-interval '2 minutes' WHERE resource_id=?",id);
        mvc.perform(get(org+"/overview").header("Authorization",tenant.token()))
                .andExpect(jsonPath("$.data.monitors[0].health").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.activeIncidents").value(0));
        mvc.perform(get(org+"/overview").param("minutes","43201").header("Authorization",tenant.token()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(path+"/timeline").header("Authorization",tenant.token()))
                .andExpect(jsonPath("$.data[0].event").value("RECOVERED"))
                .andExpect(jsonPath("$.data[2].event").value("ACKNOWLEDGED"));
        run(id,500,"DEGRADED");
        run(id,500,"UNAVAILABLE");
        var next=db.queryForObject("SELECT id FROM monitor_incidents WHERE resource_id=? AND resolved_at IS NULL",UUID.class,id);
        mvc.perform(post(org+"/incidents/"+next+"/resolve").header("Authorization",tenant.token())).andExpect(status().isOk());
        db.update("UPDATE resources SET status='INACTIVE' WHERE id=?",id);
    }
}
