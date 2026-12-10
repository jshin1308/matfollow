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

/** 역할 매퍼(F-15)의 쿼리를 PostGIS 컨테이너에서 확인한다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RoleMapperTests {

  @Autowired RoleMapper roles;
  @Autowired InvitationMapper invitations;
  @Autowired JdbcTemplate jdbc;

  UUID actorId;

  @BeforeEach
  void actor() {
    actorId =
        jdbc.queryForObject(
            "insert into app.users (public_id, nickname) values ('rolemap001', '역할') returning id",
            UUID.class);
  }

  @Test
  void createsRenamesAndReplacesPermissions() {
    assertThat(roles.insertRole("mapper_role", "매퍼", null, actorId)).isOne();
    assertThat(roles.insertRole("mapper_role", "다시", null, actorId)).isZero();
    assertThat(roles.updateRole("mapper_role", "새 이름", "설명", actorId)).isOne();
    roles.insertPermissions("mapper_role", List.of("place.read", "place.edit"), actorId);
    roles.deletePermissions("mapper_role", List.of("place.edit"));
    assertThat(roles.touchRole("mapper_role", actorId)).isOne();

    assertThat(roles.findPermissions("mapper_role")).containsExactly("place.read");
    assertThat(roles.lockRole("mapper_role").orElseThrow())
        .satisfies(row -> {
          assertThat(row.name()).isEqualTo("새 이름");
          assertThat(row.description()).isEqualTo("설명");
          assertThat(row.system()).isFalse();
        });
    assertThat(roles.findRoles()).extracting(RoleRow::code).startsWith("operator", "owner");
  }

  @Test
  void roleInUseIsCountedAndDeletedRoleDisappears() {
    roles.insertRole("mapper_used", "사용", null, actorId);
    invitations.insertInvitation(new byte[32], "mapper_used", "대기", actorId, 7);
    assertThat(roles.countRoleUse("mapper_used")).isOne();
    jdbc.update("update app.admin_invitations set revoked_at = now(), revoked_by = ?", actorId);
    jdbc.update(
        "insert into app.admins (user_id, role_code, starts_at) values (?, 'mapper_used', now())",
        actorId);
    assertThat(roles.countRoleUse("mapper_used")).isOne();

    roles.insertRole("mapper_gone", "지움", null, actorId);
    roles.insertPermissions("mapper_gone", List.of("place.read"), actorId);
    assertThat(roles.countRoleUse("mapper_gone")).isZero();
    assertThat(roles.markDeleted("mapper_gone", actorId)).isOne();

    assertThat(roles.lockRole("mapper_gone")).isEmpty();
    assertThat(roles.findPermissions("mapper_gone")).isEmpty();
    assertThat(roles.findRoles()).extracting(RoleRow::code).doesNotContain("mapper_gone");
  }
}
