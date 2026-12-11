package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.OperatorLogins;
import com.matfollow.support.OperatorLogins.Operator;
import jakarta.servlet.http.Cookie;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** 요청마다 권한 확인(F-15, FR-AUTH-04, TC-AUTH-009). */
@ApiTest
class PermissionTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  @Test
  void operatorWithoutThePermissionIsDenied() {
    Cookie session = logins.twoFactorLogin(mvc, logins.createOperator("operator"));

    var result = mvc.get().uri("/api/v1/admin/admins").cookie(session).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.FORBIDDEN)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("PERMISSION_DENIED");
  }

  @Test
  void permissionIsReadFromTheDatabaseOnEveryRequest() {
    String role = "viewer_" + randomLetters(8);
    jdbc.update("insert into app.roles (code, name) values (?, '보기')", role);
    jdbc.update(
        "insert into app.role_permissions (role_code, permission) values (?, 'admin.read')", role);
    Operator operator = logins.createOperator(role);
    Cookie session = logins.twoFactorLogin(mvc, operator);
    assertThat(mvc.get().uri("/api/v1/admin/admins").cookie(session)).hasStatusOk();

    jdbc.update("delete from app.role_permissions where role_code = ?", role);

    assertThat(mvc.get().uri("/api/v1/admin/admins").cookie(session))
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  private static String randomLetters(int length) {
    var builder = new StringBuilder();
    for (int i = 0; i < length; i++) {
      builder.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
    }
    return builder.toString();
  }

  @Test
  void defaultOperatorRoleHasOnlyKnownPermissionsAndNoOwnerOnlyOnes() {
    var seeded =
        jdbc.queryForList(
            "select permission from app.role_permissions where role_code = 'operator'",
            String.class);

    assertThat(seeded)
        .hasSize(21)
        .allMatch(name -> com.matfollow.shared.security.Permission.fromValue(name).isPresent())
        .contains("media.edit", "inquiry.reply", "restriction.apply")
        .doesNotContain(
            "admin.manage", "role.manage", "audit.read", "setting.edit", "privacy.export");
  }

  @Test
  void ownerHasEveryPermission() {
    Cookie session = logins.twoFactorLogin(mvc, logins.createOperator("owner"));

    assertThat(mvc.get().uri("/api/v1/admin/admins").cookie(session)).hasStatusOk();
  }
}
