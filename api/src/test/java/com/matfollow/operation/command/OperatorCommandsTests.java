package com.matfollow.operation.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.matfollow.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 일회용 관리 명령(FR-AUTH-05, POL-AUTH-06 ④, 결정 기록 0023): 첫 소유자 만들기와 패스키 초기화. 시험마다 트랜잭션을 되돌리므로 다른 시험이 만든
 * 소유자는 이 안에서만 끝낸다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class OperatorCommandsTests {

  @Autowired OperatorCommands commands;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void noOwnerYet() {
    jdbc.update(
        "update app.admins set ends_at = greatest(now(), starts_at + interval '1 microsecond')"
            + " where role_code = 'owner' and ends_at is null");
  }

  @Test
  void firstOwnerIsCreatedFromTheGivenAccount() {
    String subject = "g-" + UUID.randomUUID();

    String publicId = commands.bootstrapOwner("google", subject, "첫 소유자");

    UUID userId =
        jdbc.queryForObject(
            "select u.id from app.users u join app.user_identities i on i.user_id = u.id"
                + " where i.provider = 'google' and i.subject = ? and u.public_id = ?",
            UUID.class,
            subject,
            publicId);
    assertThat(
            jdbc.queryForObject(
                "select role_code from app.admins where user_id = ? and ends_at is null",
                String.class,
                userId))
        .isEqualTo("owner");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'bootstrap_owner'"
                    + " and admin_id = ? and detail ->> 'via' = 'command'",
                Integer.class,
                userId))
        .isOne();
  }

  @Test
  void bootstrapRefusesWhenAnOwnerExists() {
    commands.bootstrapOwner("google", "g-" + UUID.randomUUID(), "첫 소유자");

    assertThatThrownBy(() -> commands.bootstrapOwner("kakao", "k-" + UUID.randomUUID(), "둘째"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void bootstrapRejectsAnUnknownProvider() {
    assertThatThrownBy(() -> commands.bootstrapOwner("github", "x", "이름"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> commands.bootstrapOwner("google", " ", "이름"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void commandResetsAnOwnersPasskeysAndQueuesTheNotice() {
    jdbc.update(
        "update app.site_settings set value = '{\"recipients\": [\"ops@example.com\"]}'"
            + " where key = 'operator_alert_emails'");
    String publicId = commands.bootstrapOwner("google", "g-" + UUID.randomUUID(), "소유자");
    UUID userId =
        jdbc.queryForObject("select id from app.users where public_id = ?", UUID.class, publicId);
    jdbc.update(
        "insert into auth.user_entities (id, name, display_name) values (?, ?, '소유자')",
        "ue-" + publicId,
        userId.toString());
    jdbc.update(
        "insert into auth.user_credentials (credential_id, user_entity_user_id, public_key,"
            + " backup_eligible, backup_state, label) values (?, ?, '\\x00', false, false, '휴대폰')",
        "cred-" + publicId,
        "ue-" + publicId);

    commands.resetPasskeys(publicId, "모든 소유자가 패스키를 잃음");

    assertThat(
            jdbc.queryForObject(
                "select count(*) from auth.user_credentials where user_entity_user_id = ?",
                Integer.class,
                "ue-" + publicId))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'passkey_reset'"
                    + " and subject_user_id = ? and detail ->> 'via' = 'command'",
                Integer.class,
                userId))
        .isOne();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.mail_outbox where template = 'passkey_reset'"
                    + " and payload ->> 'publicId' = ?",
                Integer.class,
                publicId))
        .isOne();
  }

  @Test
  void resetNeedsAnActiveOperator() {
    assertThatThrownBy(() -> commands.resetPasskeys("zzzzzzzzzz", "사유"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
