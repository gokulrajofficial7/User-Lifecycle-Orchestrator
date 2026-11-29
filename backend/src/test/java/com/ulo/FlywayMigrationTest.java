package com.ulo;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("local")
class FlywayMigrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void allMigrationsAppliedCleanly() {
        var applied = flyway.info().applied();
        assertThat(applied.length).isGreaterThanOrEqualTo(12);
    }

    @Test
    void allExpectedTablesExist() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC'",
                String.class
        ).stream().map(String::toLowerCase).toList();

        assertThat(tables).contains(
                "users",
                "employees",
                "policies",
                "approval_requests",
                "provisioning_tasks",
                "access_grants",
                "audit_logs",
                "integration_configs",
                "residue_findings",
                "license_pools"
        );
    }

    @Test
    void provisioningTasksOmitsSummaryColumns() {
        List<String> columns = jdbcTemplate.queryForList(
                "SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = 'PROVISIONING_TASKS'",
                String.class
        ).stream().map(String::toLowerCase).toList();

        assertThat(columns).doesNotContain("request_summary", "response_summary");
    }

    @Test
    void auditLogsContainsGenesisRow() {
        Map<String, Object> genesis = jdbcTemplate.queryForMap(
                "SELECT seq, actor, action, entity_type, entity_id, payload_json, prev_hash, hash FROM audit_logs WHERE seq = 1"
        );

        assertThat(((Number) genesis.get("seq")).longValue()).isEqualTo(1L);
        assertThat(genesis.get("actor")).isEqualTo("SYSTEM");
        assertThat(genesis.get("action")).isEqualTo("GENESIS");
        assertThat(genesis.get("prev_hash")).isEqualTo("0000000000000000000000000000000000000000000000000000000000000000");
        assertThat(genesis.get("hash")).isEqualTo("e2dda1cb626ea531659260d19449058e0b67d24ff0cca4d11b3642795842dc0c");
    }
}
