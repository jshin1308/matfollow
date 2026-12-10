package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.matfollow.TestcontainersConfiguration;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * DB 규칙 시험의 공통 기반. 시험마다 트랜잭션을 되돌려 서로 영향을 주지 않는다.
 *
 * <p>막히는 시험은 오류 문구가 아니라 제약 이름(또는 트리거의 SQLSTATE)으로 확인한다. 한 트랜잭션에서 오류가 나면 이후 문장은 실패하므로 막히는 문장은 시험의
 * 마지막에 둔다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
abstract class DbTestSupport {

  /** PostgreSQL 오류 코드 restrict_violation(app.reject_change가 쓴다) */
  static final String RESTRICT_VIOLATION = "23001";

  @Autowired JdbcTemplate jdbc;

  static void assertViolates(String constraint, ThrowingCallable statement) {
    assertThatThrownBy(statement)
        .hasRootCauseInstanceOf(PSQLException.class)
        .rootCause()
        .extracting(e -> ((PSQLException) e).getServerErrorMessage().getConstraint())
        .isEqualTo(constraint);
  }

  static void assertSqlState(String sqlState, ThrowingCallable statement) {
    assertThatThrownBy(statement)
        .hasRootCauseInstanceOf(PSQLException.class)
        .rootCause()
        .extracting(e -> ((PSQLException) e).getSQLState())
        .isEqualTo(sqlState);
  }

  UUID user(String publicId) {
    return jdbc.queryForObject(
        "insert into app.users (public_id, nickname) values (?, '운영자') returning id",
        UUID.class,
        publicId);
  }

  void admin(UUID userId, String roleCode) {
    jdbc.update(
        "insert into app.admins (user_id, role_code, starts_at) values (?, ?, now())",
        userId,
        roleCode);
  }

  long place(String publicId) {
    return jdbc.queryForObject(
        "insert into app.places (public_id, slug, source, name, address)"
            + " values (?, 'slug', 'manual', '을지로 집', '서울 중구') returning id",
        Long.class,
        publicId);
  }

  long mediaItem(String publicId) {
    jdbc.update(
        "insert into app.platforms (code, name, category) values ('youtube', 'YouTube', 'video')"
            + " on conflict do nothing");
    long channelId =
        jdbc.queryForObject(
            "insert into app.channels (platform_code, external_id, name)"
                + " values ('youtube', ?, '먹을텐데') returning id",
            Long.class,
            "UC-" + publicId);
    return jdbc.queryForObject(
        "insert into app.media_items (public_id, platform_code, channel_id, external_id, url,"
            + " published_on) values (?, 'youtube', ?, ?, 'https://youtu.be/abc', '2026-12-01')"
            + " returning id",
        Long.class,
        publicId,
        channelId,
        "vid-" + publicId);
  }
}
