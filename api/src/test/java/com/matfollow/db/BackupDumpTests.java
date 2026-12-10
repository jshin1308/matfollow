package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.TestcontainersConfiguration;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * 매일 별도 백업의 범위(infra/backup/pg-dump-filter.txt, 결정 기록 0018). 저장소의 목록 파일로 실제 pg_dump를 뜨고 새 DB에 복원해,
 * 운영자 패스키와 앱 데이터는 남고 로그인 세션 데이터만 빠지는지 본다.
 *
 * <p>pg_dump는 다른 연결로 읽으므로 이 시험은 트랜잭션으로 되돌리지 않고, 넣은 행을 끝에서 지운다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BackupDumpTests {

  static final Path FILTER = Path.of("..", "infra", "backup", "pg-dump-filter.txt");

  @Autowired PostgreSQLContainer postgres;
  @Autowired JdbcTemplate jdbc;

  @AfterEach
  void cleanUp() throws Exception {
    jdbc.update("delete from auth.spring_session where session_id = 'backup-test-session'");
    jdbc.update("delete from auth.user_credentials where credential_id = 'backup-test-credential'");
    jdbc.update("delete from auth.user_entities where id = 'backup-test-entity'");
    jdbc.update("delete from app.blocked_terms where term = '백업시험'");
    psql(postgres.getDatabaseName(), "drop database if exists restored");
  }

  ExecResult exec(String... command) throws IOException, InterruptedException {
    ExecResult result = postgres.execInContainer(command);
    assertThat(result.getExitCode()).as(result.getStderr()).isZero();
    return result;
  }

  String psql(String database, String sql) throws IOException, InterruptedException {
    return exec(
            "psql",
            "-U",
            postgres.getUsername(),
            "-d",
            database,
            "-v",
            "ON_ERROR_STOP=1",
            "-At",
            "-c",
            sql)
        .getStdout()
        .strip();
  }

  @Test
  void dumpKeepsPasskeysAndAppDataButNotSessions() throws Exception {
    jdbc.update(
        "insert into auth.spring_session (primary_id, session_id, creation_time, last_access_time,"
            + " max_inactive_interval, expiry_time) values"
            + " ('00000000-0000-0000-0000-000000000001', 'backup-test-session', 0, 0, 1800, 0)");
    jdbc.update("insert into auth.user_entities (id, name) values ('backup-test-entity', 'owner')");
    jdbc.update(
        "insert into auth.user_credentials (credential_id, user_entity_user_id, public_key,"
            + " backup_eligible, backup_state, label) values"
            + " ('backup-test-credential', 'backup-test-entity', '\\x01', false, false, '노트북')");
    jdbc.update("insert into app.blocked_terms (kind, term) values ('spam', '백업시험')");

    postgres.copyFileToContainer(MountableFile.forHostPath(FILTER), "/tmp/pg-dump-filter.txt");
    exec(
        "pg_dump",
        "-U",
        postgres.getUsername(),
        "-d",
        postgres.getDatabaseName(),
        "--format=custom",
        "--filter=/tmp/pg-dump-filter.txt",
        "--file=/tmp/backup.dump");

    // 복구 runbook 3절: 빈 DB에 덤프를 되살린다. 확장도 덤프에 들어 있어 따로 만들지 않는다.
    psql(postgres.getDatabaseName(), "create database restored");
    exec("pg_restore", "-U", postgres.getUsername(), "-d", "restored", "/tmp/backup.dump");

    assertThat(psql("restored", "select count(*) from auth.user_credentials")).isEqualTo("1");
    assertThat(psql("restored", "select count(*) from auth.user_entities")).isEqualTo("1");
    assertThat(psql("restored", "select count(*) from app.blocked_terms")).isEqualTo("1");
    assertThat(psql("restored", "select count(*) from app.common_codes")).isNotEqualTo("0");
    // 세션 표는 구조만 있고 데이터는 없다.
    assertThat(psql("restored", "select count(*) from auth.spring_session")).isEqualTo("0");
    assertThat(psql("restored", "select to_regclass('auth.spring_session_attributes') is not null"))
        .isEqualTo("t");
    // Flyway 기록 표도 함께 있어 이후 마이그레이션을 이어서 적용할 수 있다.
    assertThat(psql("restored", "select count(*) > 0 from app.flyway_schema_history"))
        .isEqualTo("t");
  }
}
