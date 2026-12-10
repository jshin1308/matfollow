package com.matfollow.operation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.matfollow.TestcontainersConfiguration;
import com.matfollow.operation.application.AdminService.Actor;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.net.InetAddress;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 해제의 업무 규칙(F-15). 다른 시험이 만든 소유자가 같은 DB에 있어 트랜잭션 안에서 끝내고 되돌린다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminServiceTests {

  @Autowired AdminService admins;
  @Autowired JdbcTemplate jdbc;

  @Test
  void lastOwnerCannotBeRevoked() throws Exception {
    UUID owner = insertAdmin("lastowner1", "owner");
    jdbc.update(
        "update app.admins set ends_at = now() where role_code = 'owner' and ends_at is null"
            + " and user_id <> ?",
        owner);
    var view = admins.list().stream().filter(a -> a.userId().equals(owner)).findFirst().get();

    assertThatThrownBy(() ->
            admins.revoke(
                new Actor(owner, "lastowner1"),
                view.id(),
                view.etag(),
                InetAddress.getByName("127.0.0.1")))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.LAST_OWNER_REQUIRED));
  }

  @Test
  void anotherOwnerCanBeRevokedWhileOneRemains() throws Exception {
    UUID first = insertAdmin("ownerfirst", "owner");
    UUID second = insertAdmin("ownersecnd", "owner");
    var view = admins.list().stream().filter(a -> a.userId().equals(second)).findFirst().get();

    var revoked =
        admins.revoke(
            new Actor(first, "ownerfirst"),
            view.id(),
            view.etag(),
            InetAddress.getByName("127.0.0.1"));

    assertThat(revoked.endsAt()).isNotNull();
    assertThat(revoked.etag()).isNotEqualTo(view.etag());
  }

  private UUID insertAdmin(String publicId, String role) {
    UUID userId =
        jdbc.queryForObject(
            "insert into app.users (public_id, nickname) values (?, '소유자') returning id",
            UUID.class,
            publicId);
    jdbc.update(
        "insert into app.admins (user_id, role_code, starts_at) values (?, ?, now() - interval '1 day')",
        userId,
        role);
    return userId;
  }
}
