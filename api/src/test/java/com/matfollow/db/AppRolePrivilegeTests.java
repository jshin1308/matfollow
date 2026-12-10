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

  private Connection connectAsAppRole() throws SQLException {
    return DriverManager.getConnection(
        postgres.getJdbcUrl(),
        TestcontainersConfiguration.APP_ROLE,
        TestcontainersConfiguration.APP_ROLE_PASSWORD);
  }
}
