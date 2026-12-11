package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Phase 1 마이그레이션이 만든 표의 모양과 공통 규칙을 확인한다. */
class SchemaTests extends DbTestSupport {

  private static final List<String> APPEND_ONLY =
      List.of("admin_audit_logs", "event_logs", "place_status_events", "import_run_rows");

  @Test
  void phaseOneCreatesExactly38AppTables() {
    // 기반 35개 + 운영자 초대(결정 기록 0022) + 일괄 등록 2개(결정 기록 0030).
    assertThat(appTables()).hasSize(38);
  }

  @Test
  void deferredPhaseTwoTablesAreNotCreated() {
    assertThat(appTables())
        .doesNotContain(
            "reviews",
            "review_edits",
            "review_flags",
            "review_actions",
            "follows",
            "notifications",
            "user_sanctions",
            "user_lists",
            "user_list_items",
            "user_places",
            "user_consents",
            "address_points",
            "idempotency_keys",
            "event_monthly_stats");
    assertThat(columns("inquiries")).doesNotContain("review_id");
  }

  @Test
  void officialLoginTablesLiveInAuthSchema() {
    assertThat(
            jdbc.queryForList(
                "select tablename from pg_tables where schemaname = 'auth' order by tablename",
                String.class))
        .containsExactly(
            "spring_session", "spring_session_attributes", "user_credentials", "user_entities");
  }

  @Test
  void nothingIsCreatedInPublicSchemaExceptPostgis() {
    assertThat(
            jdbc.queryForList(
                "select tablename from pg_tables where schemaname = 'public'", String.class))
        .containsOnly("spatial_ref_sys");
  }

  @Test
  void everyAppTableHasCreatedAt() {
    for (String table : appTables()) {
      assertThat(columns(table)).as(table).contains("created_at");
    }
  }

  @Test
  void everyMutableAppTableHasUpdatedAtAndItsTrigger() {
    for (String table : appTables()) {
      if (APPEND_ONLY.contains(table)) {
        assertThat(columns(table)).as(table).doesNotContain("updated_at");
        continue;
      }
      assertThat(columns(table)).as(table).contains("updated_at");
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from pg_trigger t join pg_proc p on p.oid = t.tgfoid"
                      + " where t.tgrelid = ('app.' || ?)::regclass"
                      + " and p.proname = 'set_updated_at'",
                  Integer.class,
                  table))
          .as(table)
          .isEqualTo(1);
    }
  }

  @Test
  void updatedAtTriggerRefreshesTimestamp() {
    long placeId = place("p000000001");
    jdbc.update("update app.places set updated_at = '2000-01-01T00:00:00Z' where id = ?", placeId);

    jdbc.update("update app.places set address = '서울 종로구' where id = ?", placeId);

    assertThat(
            jdbc.queryForObject(
                "select updated_at = now() from app.places where id = ?", Boolean.class, placeId))
        .isTrue();
  }

  @Test
  void internalIdsAreGeneratedAlwaysByIdentity() {
    assertThat(
            jdbc.queryForList(
                "select table_name || '.' || column_name from information_schema.columns"
                    + " where table_schema = 'app' and is_identity = 'YES'"
                    + " and identity_generation <> 'ALWAYS'",
                String.class))
        .isEmpty();
  }

  @Test
  void coordinatesArePointsInWgs84() {
    assertThat(
            jdbc.queryForList(
                "select f_table_name || ':' || type || ':' || srid from public.geography_columns"
                    + " where f_table_schema = 'app' order by f_table_name",
                String.class))
        .containsExactly("license_places:Point:4326", "places:Point:4326");
  }

  @Test
  void everyConstraintHasAConventionalName() {
    assertThat(
            jdbc.queryForList(
                "select conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace"
                    + " where n.nspname = 'app'"
                    + " and conrelid <> 'app.flyway_schema_history'::regclass"
                    + " and conname !~ '_(pkey|key|check|fkey|not_null)$'",
                String.class))
        .isEmpty();
  }

  private List<String> appTables() {
    return jdbc.queryForList(
        "select tablename from pg_tables where schemaname = 'app'"
            + " and tablename <> 'flyway_schema_history' order by tablename",
        String.class);
  }

  private List<String> columns(String table) {
    return jdbc.queryForList(
        "select column_name from information_schema.columns"
            + " where table_schema = 'app' and table_name = ?",
        String.class,
        table);
  }
}
