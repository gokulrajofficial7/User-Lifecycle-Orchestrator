package com.ulo;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class MySqlFlywayContainerIT {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("ulo_test")
            .withUsername("ulo_test")
            .withPassword("ulo_test")
            .withCommand("--default-time-zone=+00:00");

    @Test
    void flywayMigrationsSucceedOnFreshMySql8() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                .locations("classpath:db/migration")
                .load();

        var result = flyway.migrate();
        assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(24);

        try (Connection conn = DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
             Statement st = conn.createStatement()) {
            ResultSet tablesCheck = st.executeQuery("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'ulo_test' AND table_name IN ('hr_events', 'reconciliation_runs', 'notifications')");
            tablesCheck.next();
            assertThat(tablesCheck.getInt(1)).isEqualTo(3);

            ResultSet colsCheck = st.executeQuery("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = 'ulo_test' AND table_name = 'employees' AND column_name IN ('revocation_due_at', 'revocation_completed_at')");
            colsCheck.next();
            assertThat(colsCheck.getInt(1)).isEqualTo(2);
        }
    }
}
