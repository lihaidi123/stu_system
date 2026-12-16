package edu.stusystem.service;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "LOGIN_IDENTIFIER_MIGRATION_TEST_URL",
        matches = "jdbc:mysql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/stu_stage4_test_migration_[A-Za-z0-9_]+(?:\\?.*)?")
class LoginIdentifierMigrationConflictMySqlTest {
    private static final String URL = System.getenv("LOGIN_IDENTIFIER_MIGRATION_TEST_URL");
    private static final String USERNAME = System.getenv("LOGIN_IDENTIFIER_MIGRATION_TEST_USERNAME");
    private static final String PASSWORD = System.getenv("LOGIN_IDENTIFIER_MIGRATION_TEST_PASSWORD");

    @Test
    void migrationFailsClosedWhenLegacyAccountsShareNormalizedCrossFieldIdentifier() {
        Flyway beforeV10 = Flyway.configure().dataSource(URL, USERNAME, PASSWORD)
                .locations("classpath:db/migration").target(MigrationVersion.fromVersion("9")).load();
        beforeV10.migrate();

        DriverManagerDataSource source = new DriverManagerDataSource(URL, USERNAME, PASSWORD);
        JdbcTemplate db = new JdbcTemplate(source);
        db.update("INSERT INTO iam_account(business_no,username,password_hash,real_name,role) VALUES "
                        + "('legacy-a','shared-login','not-a-login-hash','Legacy A','ADMIN'),"
                        + "('shared-login','legacy-b','not-a-login-hash','Legacy B','TEACHER')");

        Flyway withV10 = Flyway.configure().dataSource(URL, USERNAME, PASSWORD)
                .locations("classpath:db/migration").load();
        assertThatThrownBy(withV10::migrate)
                .isInstanceOf(FlywayException.class)
                .hasRootCauseMessage("Existing cross-account login identifier collision; resolve accounts before V10 migration");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() "
                + "AND table_name='iam_login_identifier'", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema=DATABASE() "
                + "AND routine_name='validate_iam_login_identifier_backfill'", Integer.class)).isEqualTo(1);

        withV10.repair();
        db.update("DELETE FROM iam_account WHERE business_no='shared-login'");
        withV10.migrate();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() "
                + "AND table_name='iam_login_identifier'", Integer.class)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema=DATABASE() "
                + "AND routine_name='validate_iam_login_identifier_backfill'", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT account_id FROM iam_login_identifier WHERE identifier='shared-login'", Long.class))
                .isEqualTo(db.queryForObject("SELECT id FROM iam_account WHERE business_no='legacy-a'", Long.class));
    }
}
