package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.matfollow.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 1번 마이그레이션(base)이 만드는 스키마·확장·공통 함수를 확인한다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class BaseMigrationTests {

  /** PostgreSQL 오류 코드 restrict_violation */
  private static final String RESTRICT_VIOLATION = "23001";

  @Autowired JdbcTemplate jdbc;

  @Test
  void appSchemaExists() {
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_namespace where nspname = 'app'", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void flywayHistoryLivesInAppSchema() {
    assertThat(
            jdbc.queryForObject(
                "select to_regclass('app.flyway_schema_history')::text", String.class))
        .isEqualTo("app.flyway_schema_history");
  }

  @Test
  void postgisAndTrigramExtensionsAreInstalled() {
    assertThat(
            jdbc.queryForList(
                "select extname from pg_extension where extname in ('postgis', 'pg_trgm')"
                    + " order by extname",
                String.class))
        .containsExactly("pg_trgm", "postgis");
    assertThat(
            jdbc.queryForObject(
                "select extversion from pg_extension where extname = 'postgis'", String.class))
        .startsWith("3.6.");
  }

  @Test
  void hangulInitialsTurnsSyllablesIntoInitialConsonants() {
    assertThat(initials("맛팔로우")).isEqualTo("ㅁㅍㄹㅇ");
    assertThat(initials("까치산역 2번")).isEqualTo("ㄲㅊㅅㅇ 2ㅂ");
    assertThat(initials("가힣")).isEqualTo("ㄱㅎ");
    assertThat(initials("abc")).isEqualTo("abc");
    assertThat(initials("")).isNull();
    assertThat(initials(null)).isNull();
  }

  @Test
  void hangulInitialsIsImmutableSoGeneratedColumnsCanUseIt() {
    assertThat(
            jdbc.queryForObject(
                "select provolatile from pg_proc where oid = 'app.hangul_initials(text)'::regprocedure",
                String.class))
        .isEqualTo("i");
  }

  @Test
  void setUpdatedAtRefreshesUpdatedAtOnUpdate() {
    jdbc.execute(
        "create temporary table touch_probe (id int primary key, note text,"
            + " updated_at timestamptz not null default '2000-01-01T00:00:00Z')");
    jdbc.execute(
        "create trigger touch_probe_set_updated_at before update on touch_probe"
            + " for each row execute function app.set_updated_at()");
    jdbc.update("insert into touch_probe (id, note) values (1, 'a')");

    jdbc.update("update touch_probe set note = 'b' where id = 1");

    assertThat(
            jdbc.queryForObject(
                "select updated_at = now() from touch_probe where id = 1", Boolean.class))
        .isTrue();
  }

  @Test
  void rejectChangeBlocksUpdate() {
    createAppendOnlyProbe();

    assertThatThrownBy(() -> jdbc.update("update append_probe set id = 2"))
        .hasRootCauseInstanceOf(PSQLException.class)
        .rootCause()
        .hasMessageContaining("append_probe is append-only")
        .extracting(e -> ((PSQLException) e).getSQLState())
        .isEqualTo(RESTRICT_VIOLATION);
  }

  @Test
  void rejectChangeBlocksDelete() {
    createAppendOnlyProbe();

    assertThatThrownBy(() -> jdbc.update("delete from append_probe"))
        .hasRootCauseInstanceOf(PSQLException.class)
        .rootCause()
        .extracting(e -> ((PSQLException) e).getSQLState())
        .isEqualTo(RESTRICT_VIOLATION);
  }

  private void createAppendOnlyProbe() {
    jdbc.execute("create temporary table append_probe (id int primary key)");
    jdbc.execute(
        "create trigger append_probe_append_only before update or delete on append_probe"
            + " for each row execute function app.reject_change()");
    jdbc.update("insert into append_probe values (1)");
  }

  private String initials(String text) {
    return jdbc.queryForObject("select app.hangul_initials(?)", String.class, text);
  }
}
