package com.matfollow.operation.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.matfollow.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 패스키 매퍼(결정 기록 0020)의 쿼리를 PostGIS 컨테이너에서 확인한다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class PasskeyMapperTests {

  @Autowired PasskeyMapper passkeys;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void passkeyUsers() {
    jdbc.update(
        "insert into auth.user_entities (id, name, display_name) values ('ue-a', 'a', 'a')");
    jdbc.update(
        "insert into auth.user_entities (id, name, display_name) values ('ue-b', 'b', 'b')");
    credential("cred-a2", "ue-a", "노트북", "2026-12-10 10:00:00");
    credential("cred-a1", "ue-a", "휴대폰", "2026-12-10 09:00:00");
    credential("cred-b1", "ue-b", "휴대폰", "2026-12-10 09:00:00");
  }

  @Test
  void locksTheUserEntityByName() {
    assertThat(passkeys.lockUserEntity("a")).isEqualTo("ue-a");
    assertThat(passkeys.lockUserEntity("nobody")).isNull();
  }

  @Test
  void listsPasskeysInRegistrationOrder() {
    assertThat(passkeys.findPasskeys("ue-a"))
        .extracting(PasskeyRow::credentialId)
        .containsExactly("cred-a1", "cred-a2");
    assertThat(passkeys.findPasskeysByName("a"))
        .extracting(PasskeyRow::label)
        .containsExactly("휴대폰", "노트북");
    assertThat(passkeys.findPasskeysByName("a").getFirst().lastUsed()).isNull();
  }

  @Test
  void deletesOnlyThePasskeyOfThatUser() {
    assertThat(passkeys.deletePasskey("ue-a", "cred-b1")).isZero();
    assertThat(passkeys.deletePasskey("ue-a", "cred-a1")).isOne();
    assertThat(passkeys.findPasskeys("ue-a")).hasSize(1);
    assertThat(passkeys.findPasskeys("ue-b")).hasSize(1);
  }

  @Test
  void passkeyUserNameIsUnique() {
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into auth.user_entities (id, name, display_name) values ('ue-c', 'a', 'a')"))
        .isInstanceOf(DuplicateKeyException.class);
  }

  private void credential(String id, String userEntityId, String label, String created) {
    jdbc.update(
        "insert into auth.user_credentials (credential_id, user_entity_user_id, public_key,"
            + " backup_eligible, backup_state, label, created)"
            + " values (?, ?, '\\x00'::bytea, false, false, ?, cast(? as timestamp))",
        id,
        userEntityId,
        label,
        created);
  }
}
