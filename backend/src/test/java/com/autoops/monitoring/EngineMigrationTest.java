package com.autoops.monitoring;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named="ENGINE_TEST_DB",matches="jdbc:postgresql://.+")
class EngineMigrationTest {
    @Test
    void migrationAndSecondBootPreserveOwnershipSamplesAndSchedule() {
        var schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        var source = new DriverManagerDataSource(System.getenv("ENGINE_TEST_DB")+"?currentSchema="+schema,
                System.getenv().getOrDefault("DB_USER", System.getProperty("user.name")),
                System.getenv().getOrDefault("DB_PASSWORD",""));
        Flyway.configure().dataSource(source).schemas(schema).target("19").load().migrate();
        var db = new JdbcTemplate(source);
        var org = UUID.randomUUID();
        var resource = UUID.randomUUID();
        long owner = db.queryForObject("INSERT INTO users(username,password) VALUES ('fixture','disabled') RETURNING id",Long.class);
        db.update("INSERT INTO organizations(id,name,personal_owner_id) VALUES (?,'Private',?)",org,owner);
        db.update("INSERT INTO organization_memberships VALUES (?,?,'OWNER')",org,owner);
        db.update("""
                INSERT INTO resources(id,user_id,resource_name,resource_type,resource_url,status)
                VALUES (?,?,'Original','WEBSITE','https://fixture.autoops.test/','ACTIVE')
                """,resource,owner);
        db.update("INSERT INTO metrics(resource_id,metric_type,metric_value) VALUES (?,'AVAILABILITY',100)",resource);
        Flyway.configure().dataSource(source).schemas(schema).load().migrate();
        var jobs = db.queryForList("SELECT * FROM monitor_jobs");
        assertThat(jobs).hasSize(1);
        assertThat(jobs.getFirst()).containsEntry("resource_id",resource).containsEntry("organization_id",org);
        assertThat(jobs.getFirst().get("due_at")).isNotNull();
        Flyway.configure().dataSource(source).schemas(schema).load().migrate();
        assertThat(db.queryForList("SELECT * FROM monitor_jobs")).isEqualTo(jobs);
        assertThat(db.queryForObject("SELECT user_id FROM resources WHERE id=?",Long.class,resource)).isEqualTo(owner);
        assertThat(db.queryForObject("SELECT metric_value FROM metrics WHERE resource_id=?",Double.class,resource)).isEqualTo(100);
    }
}
