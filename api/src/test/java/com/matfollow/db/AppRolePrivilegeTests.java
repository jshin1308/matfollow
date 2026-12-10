package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.matfollow.TestcontainersConfiguration;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 실행 역할(matfollow_app)은 표 구조를 바꿀 수 없고, 허락받은 것만 할 수 있다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AppRolePrivilegeTests {

  @Autowired PostgreSQLContainer postgres;

  @Test
  void appRoleCanUseAppSchema() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement();
        ResultSet rs = statement.executeQuery("select app.hangul_initials('맛')")) {
      assertThat(rs.next()).isTrue();
      assertThat(rs.getString(1)).isEqualTo("ㅁ");
    }
  }

  @Test
  void appRoleCannotCreateTablesInAppSchema() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement()) {
      assertThatThrownBy(() -> statement.execute("create table app.intruder (id int)"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied for schema app");
    }
  }

  @Test
  void appRoleCannotCreateTablesInPublicSchema() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement()) {
      assertThatThrownBy(() -> statement.execute("create table public.intruder (id int)"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied for schema public");
    }
  }

  @Test
  void appRoleCanWriteRowsIncludingIdentityColumns() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement()) {
      connection.setAutoCommit(false);
      statement.execute(
          "insert into app.places (public_id, slug, source, name, address)"
              + " values ('p000000001', 'a', 'manual', '을지로 집', '서울')");
      statement.execute("update app.places set address = '서울 중구'");
      statement.execute(
          "insert into app.place_status_events (place_id, status, source, observed_on)"
              + " select id, 'closed', 'license', current_date from app.places");
      try (ResultSet rs = statement.executeQuery("select status from app.places")) {
        assertThat(rs.next()).isTrue();
        assertThat(rs.getString(1)).isEqualTo("closed");
      }
      statement.execute("delete from app.places where false");
      statement.execute("select count(*) from auth.spring_session");
      connection.rollback();
    }
  }

  @Test
  void appRoleCanChangeSettingsThroughTheValueCheck() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement()) {
      connection.setAutoCommit(false);
      statement.execute(
          "update app.site_settings set value = '{\"recipients\": [\"ops@example.com\"]}'"
              + " where key = 'operator_alert_emails'");
      assertThatThrownBy(() ->
              statement.execute(
                  "update app.site_settings set value = '\"on\"' where key = 'maintenance'"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("site_settings_value_check");
      connection.rollback();
    }
  }

  @Test
  void appRoleCannotUpdateAppendOnlyTables() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement()) {
      assertThatThrownBy(() -> statement.execute("update app.admin_audit_logs set reason = 'x'"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied for table admin_audit_logs");
    }
  }

  @Test
  void appRoleCannotReadMigrationHistory() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement()) {
      assertThatThrownBy(() -> statement.execute("select * from app.flyway_schema_history"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("permission denied for table flyway_schema_history");
    }
  }

  @Test
  void appRoleHasPrivilegesOnEveryAppTable() throws SQLException {
    try (Connection connection = connectAsAppRole();
        Statement statement = connection.createStatement();
        ResultSet rs =
            statement.executeQuery(
                "select c.relname from pg_class c join pg_namespace n on n.oid = c.relnamespace"
                    + " where n.nspname = 'app' and c.relkind = 'r'"
                    + " and c.relname <> 'flyway_schema_history'"
                    + " and not (has_table_privilege(current_user, c.oid, 'select')"
                    + " and has_table_privilege(current_user, c.oid, 'insert'))")) {
      assertThat(rs.next()).as("tables missing grants").isFalse();
    }
  }

  private Connection connectAsAppRole() throws SQLException {
    return DriverManager.getConnection(
        postgres.getJdbcUrl(),
        TestcontainersConfiguration.APP_ROLE,
        TestcontainersConfiguration.APP_ROLE_PASSWORD);
  }
}
