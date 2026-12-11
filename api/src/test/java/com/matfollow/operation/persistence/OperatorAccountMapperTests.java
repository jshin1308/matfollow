package com.matfollow.operation.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.TestcontainersConfiguration;
import com.matfollow.shared.audit.AdminAuditLogEntry;
import com.matfollow.shared.audit.AdminAuditLogMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 운영자 계정 매퍼(F-14·F-15)와 활동 기록 매퍼(F-16)의 쿼리를 PostGIS 컨테이너에서 확인한다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class OperatorAccountMapperTests {

  @Autowired OperatorAccountMapper accounts;
  @Autowired AdminAuditLogMapper auditLogs;
  @Autowired JdbcTemplate jdbc;

  UUID userId;
  long identityId;

  @BeforeEach
  void operator() {
    userId =
        jdbc.queryForObject(
            "insert into app.users (public_id, nickname) values ('mapper0001', '매퍼') returning id",
            UUID.class);
    identityId =
        jdbc.queryForObject(
            "insert into app.user_identities (user_id, provider, subject) values (?, 'google', 'g-1')"
                + " returning id",
            Long.class,
            userId);
    jdbc.update(
        "insert into app.admins (user_id, role_code, starts_at) values (?, 'operator', now() - interval '1 hour')",
        userId);
  }

  @Test
  void findsTheLoginIdentityOfAnActiveOperator() {
    assertThat(accounts.findLoginIdentity("google", "g-1"))
        .contains(new OperatorIdentityRow(identityId, userId, "mapper0001"));
    assertThat(accounts.findLoginIdentity("kakao", "g-1")).isEmpty();
  }

  @Test
  void appointmentThatHasNotStartedDoesNotCount() {
    jdbc.update(
        "update app.admins set starts_at = now() + interval '1 day' where user_id = ?", userId);

    assertThat(accounts.findLoginIdentity("google", "g-1")).isEmpty();
    assertThat(accounts.findActiveOperator(userId)).isEmpty();
  }

  @Test
  void findsTheActiveOperatorWithTheRoleName() {
    assertThat(accounts.findActiveOperator(userId))
        .contains(new OperatorRow(userId, "mapper0001", "매퍼", "operator", "운영자"));
  }

  @Test
  void deletedRoleGivesNoOperator() {
    jdbc.update("update app.roles set deleted_at = now() where code = 'operator'");

    assertThat(accounts.findActiveOperator(userId)).isEmpty();
  }

  @Test
  void listsRolePermissionsInOrder() {
    jdbc.update("insert into app.roles (code, name) values ('mapper', '시험')");
    jdbc.update(
        "insert into app.role_permissions (role_code, permission) values ('mapper', 'place.read'),"
            + " ('mapper', 'media.edit')");

    assertThat(accounts.findRolePermissions("mapper")).containsExactly("media.edit", "place.read");
  }

  @Test
  void marksTheLastLogin() {
    assertThat(accounts.markLoggedIn(identityId)).isOne();

    assertThat(
            jdbc.queryForObject(
                "select last_login_at is not null from app.user_identities where id = ?",
                Boolean.class,
                identityId))
        .isTrue();
  }

  @Test
  void insertsAnActivityLogWithInetAndJson() {
    auditLogs.insert(
        new AdminAuditLogEntry(
            userId, "login", "users", "mapper0001", null, "2001:db8::1", null, "{\"a\": 1}"));

    var row =
        jdbc.queryForMap(
            "select host(client_ip) as ip, detail::text as detail, occurred_at is not null as at"
                + " from app.admin_audit_logs where admin_id = ?",
            userId);
    assertThat(row).containsEntry("ip", "2001:db8::1").containsEntry("detail", "{\"a\": 1}");
    assertThat(row).containsEntry("at", true);
  }
}
