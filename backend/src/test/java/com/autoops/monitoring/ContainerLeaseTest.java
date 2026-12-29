package com.autoops.monitoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@EnabledIfEnvironmentVariable(named="RUN_CONTAINER_TESTS", matches="true")
@SpringBootTest(properties={"app.engine.workers=0","app.engine.failures=1","app.catalog.enabled=false"})
class ContainerLeaseTest {
    @Container static final PostgreSQLContainer<?> postgres=new PostgreSQLContainer<>("postgres:16-alpine")
            .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withPortBindings(
                    new com.github.dockerjava.api.model.PortBinding(
                            com.github.dockerjava.api.model.Ports.Binding.bindIp("127.0.0.1"),
                            new com.github.dockerjava.api.model.ExposedPort(5432))));

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url",postgres::getJdbcUrl);
        properties.add("spring.datasource.username",postgres::getUsername);
        properties.add("spring.datasource.password",postgres::getPassword);
    }

    @Autowired JdbcTemplate db;
    @Autowired CheckQueue queue;
    @Autowired CheckResults results;
    @Autowired WorkerHealth worker;

    @Test void duplicateFailureDeliveryOnlyCommitsOneOpening() throws Exception {
        var org=UUID.randomUUID();
        long owner=db.queryForObject("INSERT INTO users(username,password) VALUES ('fixture','disabled') RETURNING id",Long.class);
        db.update("INSERT INTO organizations(id,name,personal_owner_id) VALUES (?,'Lab',?)",org,owner);
        db.update("INSERT INTO organization_memberships VALUES (?,?,'OWNER')",org,owner);
        db.update("""
                INSERT INTO resources(user_id,resource_name,resource_type,resource_url,status)
                VALUES (?,'Target','WEBSITE','https://fixture.autoops.test/','ACTIVE')
                """,owner);
        var lease=queue.claim();
        assertThat(queue.claim()).isNull();
        var reply=new HttpProbe.ProbeResult(503,22,false,null,Instant.now(),"");
        db.update("UPDATE monitor_jobs SET worker_id=?",UUID.randomUUID());
        assertThat(results.accept(lease,reply)).isFalse();
        db.update("UPDATE monitor_jobs SET worker_id=?",worker.id);
        var barrier=new CyclicBarrier(2);
        try (var pool=Executors.newFixedThreadPool(2)) {
            Callable<Boolean> deliver=()->{barrier.await(3,TimeUnit.SECONDS);return results.accept(lease,reply);};
            var first=pool.submit(deliver);
            var second=pool.submit(deliver);
            assertThat(java.util.List.of(first.get(),second.get())).containsExactlyInAnyOrder(true,false);
        }
        for (String table:java.util.List.of("monitor_runs","monitor_incidents","incident_events"))
            assertThat(db.queryForObject("SELECT count(*) FROM "+table,Long.class)).isOne();
        assertThat(db.queryForObject("SELECT worker_id FROM monitor_runs",UUID.class)).isEqualTo(worker.id);
    }
}
