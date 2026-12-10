package com.matfollow.operation.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.TestcontainersConfiguration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 운영자 초대 매퍼(F-15, 결정 기록 0022)의 쿼리를 PostGIS 컨테이너에서 확인한다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class InvitationMapperTests {

  @Autowired InvitationMapper invitations;
  @Autowired JdbcTemplate jdbc;

  UUID ownerId;

  @BeforeEach
  void owner() {
    ownerId =
        jdbc.queryForObject(
            "insert into app.users (public_id, nickname) values ('invite0001', '소유자') returning id",
            UUID.class);
  }

  @Test
  void invitationIsClaimableOnlyWhilePending() {
    byte[] hash = hash(1);
    long id = invitations.insertInvitation(hash, "operator", "새 운영자", ownerId, 7);

    assertThat(invitations.findClaimableId(hash)).contains(id);
    assertThat(invitations.findClaimableId(hash(2))).isEmpty();
    InvitationRow row = invitations.lockInvitation(id).orElseThrow();
    assertThat(row.status()).isEqualTo("pending");
    assertThat(row.roleName()).isEqualTo("운영자");
    assertThat(row.createdByPublicId()).isEqualTo("invite0001");

    assertThat(invitations.revokeInvitation(id, ownerId)).isOne();
    assertThat(invitations.revokeInvitation(id, ownerId)).isZero();
    assertThat(invitations.acceptInvitation(id, ownerId)).isZero();
    assertThat(invitations.findClaimableId(hash)).isEmpty();
    assertThat(invitations.lockInvitation(id).orElseThrow().status()).isEqualTo("revoked");
  }

  @Test
  void statusesAreComputedFromTheRow() {
    long expired = invitations.insertInvitation(hash(3), "operator", "만료", ownerId, 7);
    jdbc.update(
        "update app.admin_invitations set created_at = now() - interval '8 days',"
            + " expires_at = now() - interval '1 day' where id = ?",
        expired);
    long accepted = invitations.insertInvitation(hash(4), "operator", "수락", ownerId, 7);
    assertThat(invitations.acceptInvitation(accepted, ownerId)).isOne();

    List<InvitationRow> rows = invitations.findInvitations();

    assertThat(rows)
        .filteredOn(row -> row.id() == expired)
        .singleElement()
        .extracting(InvitationRow::status)
        .isEqualTo("expired");
    assertThat(rows)
        .filteredOn(row -> row.id() == accepted)
        .singleElement()
        .satisfies(row -> {
          assertThat(row.status()).isEqualTo("accepted");
          assertThat(row.acceptedPublicId()).isEqualTo("invite0001");
        });
    assertThat(invitations.findClaimableId(hash(3))).isEmpty();
  }

  @Test
  void registersAMemberAndAnAppointment() {
    assertThat(invitations.insertUser("invite0001", "겹침")).isEmpty();
    UUID userId = invitations.insertUser("invite0002", "새 운영자").orElseThrow();
    long identityId = invitations.insertIdentity(userId, "google", "g-invite");

    assertThat(invitations.findIdentityUser("google", "g-invite"))
        .contains(new IdentityUserRow(identityId, userId, "invite0002", "active"));
    assertThat(invitations.hasOpenAdmin(userId)).isFalse();
    invitations.insertAdmin(userId, "operator", ownerId);
    assertThat(invitations.hasOpenAdmin(userId)).isTrue();
  }

  @Test
  void deletedRoleIsNotLocked() {
    jdbc.update("insert into app.roles (code, name, deleted_at) values ('gone_role', '지움', now())");

    assertThat(invitations.lockLiveRoleForShare("operator")).isEqualTo("operator");
    assertThat(invitations.lockLiveRoleForShare("gone_role")).isNull();
  }

  private static byte[] hash(int seed) {
    byte[] value = new byte[32];
    value[0] = (byte) seed;
    return value;
  }
}
