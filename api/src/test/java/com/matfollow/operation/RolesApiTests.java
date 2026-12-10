package com.matfollow.operation;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.OperatorLogins;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 역할과 권한 연결(F-15, API 명세서 9.7). */
@ApiTest
class RolesApiTests {

  static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  Cookie owner;
  String ownerUserId;

  @BeforeEach
  void ownerSession() {
    var operator = logins.createOperator("owner");
    ownerUserId = operator.userId().toString();
    owner = logins.twoFactorLogin(mvc, operator);
  }

  @Test
  void createdRoleGetsPermissionsReplacedAndAudited() throws Exception {
    String code = newCode();
    MvcTestResult created =
        OperatorLogins.postJson(
            mvc,
            owner,
            "/api/v1/admin/roles",
            Map.of("code", code, "name", "편집자", "description", "근거 입력만"));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created).bodyJson().extractingPath("$.permissions").asArray().isEmpty();

    MvcTestResult replaced =
        put(code, etag(code), List.of("media.read", "media.edit", "media.read"));

    assertThat(replaced).hasStatusOk();
    assertThat(replaced)
        .bodyJson()
        .extractingPath("$.permissions")
        .asArray()
        .containsExactly("media.edit", "media.read");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'grant'"
                    + " and target_table = 'roles' and target_id = ? and admin_id = cast(? as uuid)",
                Integer.class,
                code,
                ownerUserId))
        .isOne();

    put(code, etag(code), List.of("media.read"));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'revoke'"
                    + " and target_table = 'roles' and target_id = ?",
                Integer.class,
                code))
        .isOne();
  }

  @Test
  void unknownPermissionIsRejected() throws Exception {
    String code = create();

    MvcTestResult result = put(code, etag(code), List.of("place.fly"));

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNKNOWN_PERMISSION");
  }

  @Test
  void ownerRoleIsImmutable() throws Exception {
    MvcTestResult permissions = put("owner", etag("owner"), List.of("place.read"));
    assertThat(permissions).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(permissions).bodyJson().extractingPath("$.code").isEqualTo("SYSTEM_ROLE_IMMUTABLE");

    MvcTestResult deleted = delete("operator", etag("operator"));
    assertThat(deleted).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(deleted).bodyJson().extractingPath("$.code").isEqualTo("SYSTEM_ROLE_IMMUTABLE");
  }

  @Test
  void duplicateRoleCodeConflicts() {
    String code = create();

    MvcTestResult result =
        OperatorLogins.postJson(
            mvc, owner, "/api/v1/admin/roles", Map.of("code", code, "name", "다시"));

    assertThat(result).hasStatus(HttpStatus.CONFLICT);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("ALREADY_EXISTS");
  }

  @Test
  void roleIsRenamedWithTheCurrentEtagOnly() throws Exception {
    String code = create();
    String etag = etag(code);

    MvcTestResult renamed =
        mvc.patch()
            .uri("/api/v1/admin/roles/{code}", code)
            .cookie(owner)
            .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, owner))
            .header("If-Match", etag)
            .contentType("application/merge-patch+json")
            .content("{\"name\":\"검수자\"}")
            .exchange();
    assertThat(renamed).hasStatusOk();
    assertThat(renamed).bodyJson().extractingPath("$.name").isEqualTo("검수자");

    assertThat(put(code, etag, List.of())).hasStatus(HttpStatus.PRECONDITION_FAILED);
  }

  @Test
  void roleInUseCannotBeDeletedButAnUnusedOneCan() throws Exception {
    String used = create();
    logins.createOperator(used);
    MvcTestResult conflict = delete(used, etag(used));
    assertThat(conflict).hasStatus(HttpStatus.CONFLICT);

    String unused = create();
    assertThat(delete(unused, etag(unused))).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(roles()).noneMatch(role -> role.path("code").asString().equals(unused));
  }

  private String create() {
    String code = newCode();
    assertThat(
            OperatorLogins.postJson(
                mvc, owner, "/api/v1/admin/roles", Map.of("code", code, "name", "시험 역할")))
        .hasStatus(HttpStatus.CREATED);
    return code;
  }

  private MvcTestResult put(String code, String etag, List<String> permissions) {
    return mvc.put()
        .uri("/api/v1/admin/roles/{code}/permissions", code)
        .cookie(owner)
        .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, owner))
        .header("If-Match", etag)
        .contentType(MediaType.APPLICATION_JSON)
        .content(JSON.writeValueAsString(Map.of("permissions", permissions)))
        .exchange();
  }

  private MvcTestResult delete(String code, String etag) {
    return mvc.delete()
        .uri("/api/v1/admin/roles/{code}", code)
        .cookie(owner)
        .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, owner))
        .header("If-Match", etag)
        .exchange();
  }

  private String etag(String code) throws Exception {
    return roles().stream()
        .filter(role -> role.path("code").asString().equals(code))
        .findFirst()
        .orElseThrow()
        .path("etag")
        .asString();
  }

  private List<JsonNode> roles() throws Exception {
    MvcTestResult list = mvc.get().uri("/api/v1/admin/roles").cookie(owner).exchange();
    assertThat(list).hasStatusOk();
    var items = new java.util.ArrayList<JsonNode>();
    JSON.readTree(list.getResponse().getContentAsString()).path("items").forEach(items::add);
    return items;
  }

  private static String newCode() {
    var code = new StringBuilder("role_");
    for (int i = 0; i < 10; i++) {
      code.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
    }
    return code.toString();
  }
}
