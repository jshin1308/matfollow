package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.support.OperatorLogins;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 권한 시험표(API 명세서 7장, 시험 명세서 6.4.1, NFR-SEC-03, TC-AUTH-013). 모든 운영 API를 네 사용자로 부른다: 비회원, 2단계 전 운영자,
 * 권한 없는 운영자, 그 권한만 가진 운영자. 새 운영 API를 만들면 {@link #ROWS}에 한 줄을 더해야 이 시험이 통과한다.
 */
@ApiTest
class AdminPermissionMatrixTests {

  /** 시험표 한 줄: 부를 요청과 필요한 권한. 본문은 형식 검사를 통과하는 견본이다(권한 확인은 본문을 읽은 뒤에 돈다). */
  /** 본문이 이 글자로 시작하면 나머지를 파일로 올린다. */
  private static final String MULTIPART = "multipart:";

  record Row(HttpMethod method, String pattern, String uri, String body, Permission permission) {
    String endpoint() {
      return method + " " + pattern;
    }
  }

  static final List<Row> ROWS =
      List.of(
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/admins",
              "/api/v1/admin/admins",
              null,
              Permission.ADMIN_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/admins/{id}:revoke",
              "/api/v1/admin/admins/999999999:revoke",
              null,
              Permission.ADMIN_MANAGE),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/admins/{id}:resetPasskeys",
              "/api/v1/admin/admins/999999999:resetPasskeys",
              "{\"reason\":\"시험표\"}",
              Permission.ADMIN_MANAGE),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/permissions",
              "/api/v1/admin/permissions",
              null,
              Permission.ROLE_READ),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/invitations",
              "/api/v1/admin/invitations",
              null,
              Permission.ADMIN_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/invitations",
              "/api/v1/admin/invitations",
              "{\"roleCode\":\"operator\",\"nickname\":\"시험표\"}",
              Permission.ADMIN_MANAGE),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/invitations/{id}:revoke",
              "/api/v1/admin/invitations/999999999:revoke",
              null,
              Permission.ADMIN_MANAGE),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/roles",
              "/api/v1/admin/roles",
              null,
              Permission.ROLE_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/roles",
              "/api/v1/admin/roles",
              "{\"code\":\"matrix_created\",\"name\":\"시험표\"}",
              Permission.ROLE_MANAGE),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/roles/{code}",
              "/api/v1/admin/roles/nosuchrole",
              "{\"name\":\"시험표\"}",
              Permission.ROLE_MANAGE),
          new Row(
              HttpMethod.PUT,
              "/api/{version}/admin/roles/{code}/permissions",
              "/api/v1/admin/roles/nosuchrole/permissions",
              "{\"permissions\":[]}",
              Permission.ROLE_MANAGE),
          new Row(
              HttpMethod.DELETE,
              "/api/{version}/admin/roles/{code}",
              "/api/v1/admin/roles/nosuchrole",
              null,
              Permission.ROLE_MANAGE),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/places",
              "/api/v1/admin/places",
              null,
              Permission.PLACE_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/places",
              "/api/v1/admin/places",
              "{\"licenseMgmtNo\":\"matrix-none\"}",
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/places/{publicId}",
              "/api/v1/admin/places/nosuchplac",
              null,
              Permission.PLACE_READ),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/places/{publicId}",
              "/api/v1/admin/places/nosuchplac",
              "{\"name\":\"시험표\"}",
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.PUT,
              "/api/{version}/admin/places/{publicId}/hours",
              "/api/v1/admin/places/nosuchplac/hours",
              "{\"hours\":[]}",
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.PUT,
              "/api/{version}/admin/places/{publicId}/links",
              "/api/v1/admin/places/nosuchplac/links",
              "{\"links\":[]}",
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.PUT,
              "/api/{version}/admin/places/{publicId}/names",
              "/api/v1/admin/places/nosuchplac/names",
              "{\"names\":[]}",
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.DELETE,
              "/api/{version}/admin/places/{publicId}",
              "/api/v1/admin/places/nosuchplac",
              null,
              Permission.PLACE_DELETE),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/places/{publicId}/status-events",
              "/api/v1/admin/places/nosuchplac/status-events",
              "{\"status\":\"open\",\"observedOn\":\"2026-01-01\"}",
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/license-places",
              "/api/v1/admin/license-places?q=matrix",
              null,
              Permission.PLACE_READ),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/people",
              "/api/v1/admin/people",
              null,
              Permission.PERSON_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/people",
              "/api/v1/admin/people",
              "{\"name\":\"시험\"}",
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/people/{publicId}",
              "/api/v1/admin/people/nosuchpers",
              null,
              Permission.PERSON_READ),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/people/{publicId}",
              "/api/v1/admin/people/nosuchpers",
              "{\"name\":\"시험\"}",
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.DELETE,
              "/api/{version}/admin/people/{publicId}",
              "/api/v1/admin/people/nosuchpers",
              null,
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/channels",
              "/api/v1/admin/channels",
              null,
              Permission.PERSON_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/channels",
              "/api/v1/admin/channels",
              "{\"name\":\"시험\"}",
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/channels/{id}",
              "/api/v1/admin/channels/999999999",
              null,
              Permission.PERSON_READ),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/channels/{id}",
              "/api/v1/admin/channels/999999999",
              "{\"name\":\"시험\"}",
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.DELETE,
              "/api/{version}/admin/channels/{id}",
              "/api/v1/admin/channels/999999999",
              null,
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/programs",
              "/api/v1/admin/programs",
              null,
              Permission.PERSON_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/programs",
              "/api/v1/admin/programs",
              "{\"channelId\":999999999,\"name\":\"시험\"}",
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/programs/{id}",
              "/api/v1/admin/programs/999999999",
              null,
              Permission.PERSON_READ),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/programs/{id}",
              "/api/v1/admin/programs/999999999",
              "{\"name\":\"시험\"}",
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.DELETE,
              "/api/{version}/admin/programs/{id}",
              "/api/v1/admin/programs/999999999",
              null,
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.PUT,
              "/api/{version}/admin/programs/{id}/hosts",
              "/api/v1/admin/programs/999999999/hosts",
              "{\"personIds\":[]}",
              Permission.PERSON_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/media-items",
              "/api/v1/admin/media-items",
              null,
              Permission.MEDIA_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/media-items",
              "/api/v1/admin/media-items",
              "{\"url\":\"https://youtu.be/aaaaaaaaaaa\",\"channelId\":999999999,\"publishedOn\":\"2026-01-01\",\"sponsored\":false}",
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/media-items/{publicId}",
              "/api/v1/admin/media-items/nosuchmedi",
              null,
              Permission.MEDIA_READ),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/media-items/{publicId}",
              "/api/v1/admin/media-items/nosuchmedi",
              "{\"title\":\"시험\"}",
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.PUT,
              "/api/{version}/admin/media-items/{publicId}/people",
              "/api/v1/admin/media-items/nosuchmedi/people",
              "{\"people\":[]}",
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/media-items/{publicId}:skip",
              "/api/v1/admin/media-items/nosuchmedi:skip",
              "{\"reason\":\"overseas\"}",
              Permission.MEDIA_PUBLISH),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/media-items/{publicId}/visits",
              "/api/v1/admin/media-items/nosuchmedi/visits",
              "{\"placeId\":\"nosuchplac\"}",
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/visits/{id}",
              "/api/v1/admin/visits/999999999",
              "{\"summary\":\"시험\"}",
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.PUT,
              "/api/{version}/admin/visits/{id}/menus",
              "/api/v1/admin/visits/999999999/menus",
              "{\"menus\":[]}",
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/visits/{id}:publish",
              "/api/v1/admin/visits/999999999:publish",
              "{\"placeIdentified\":true,\"sponsorshipChecked\":true,\"domestic\":true,\"noConflict\":true,\"originalSourceChecked\":true}",
              Permission.MEDIA_PUBLISH),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/visits/{id}:skip",
              "/api/v1/admin/visits/999999999:skip",
              "{\"reason\":\"overseas\"}",
              Permission.MEDIA_PUBLISH),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/visits/{id}:unlink",
              "/api/v1/admin/visits/999999999:unlink",
              "{\"reason\":\"wrong_link\"}",
              Permission.MEDIA_PUBLISH),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/intake-items",
              "/api/v1/admin/intake-items",
              null,
              Permission.INTAKE_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/intake-items",
              "/api/v1/admin/intake-items",
              "{\"url\":\"https://youtu.be/aaaaaaaaaaa\"}",
              Permission.INTAKE_CREATE),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/intake-items/{id}:claim",
              "/api/v1/admin/intake-items/999999999:claim",
              null,
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/intake-items/{id}:release",
              "/api/v1/admin/intake-items/999999999:release",
              null,
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/intake-items/{id}:skip",
              "/api/v1/admin/intake-items/999999999:skip",
              "{\"reason\":\"overseas\"}",
              Permission.MEDIA_EDIT),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/imports",
              "/api/v1/admin/imports",
              "multipart:영상 주소,채널,게시일,상호,주소",
              Permission.MEDIA_IMPORT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/imports/{id}",
              "/api/v1/admin/imports/999999999",
              null,
              Permission.MEDIA_IMPORT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/inquiries",
              "/api/v1/admin/inquiries",
              null,
              Permission.INQUIRY_READ),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/inquiries/{id}",
              "/api/v1/admin/inquiries/999999",
              null,
              Permission.INQUIRY_READ),
          new Row(
              HttpMethod.PATCH,
              "/api/{version}/admin/inquiries/{id}",
              "/api/v1/admin/inquiries/999999",
              "{}",
              Permission.INQUIRY_HANDLE),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/inquiries/{id}:reply",
              "/api/v1/admin/inquiries/999999:reply",
              "{\"body\":\"x\"}",
              Permission.INQUIRY_REPLY),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/inquiries/{id}:reveal-email",
              "/api/v1/admin/inquiries/999999:reveal-email",
              "{\"reason\":\"x\"}",
              Permission.PRIVACY_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/inquiries/{id}:export",
              "/api/v1/admin/inquiries/999999:export",
              "{\"reason\":\"x\"}",
              Permission.PRIVACY_EXPORT),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/inquiries/{id}:to-intake",
              "/api/v1/admin/inquiries/999999:to-intake",
              null,
              Permission.INTAKE_CREATE),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/mail-outbox",
              "/api/v1/admin/mail-outbox",
              null,
              Permission.MAIL_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/mail-outbox/{id}:retry",
              "/api/v1/admin/mail-outbox/999999:retry",
              null,
              Permission.MAIL_RETRY),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/place-license-candidates",
              "/api/v1/admin/place-license-candidates",
              null,
              Permission.PLACE_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/place-license-candidates/{id}:link",
              "/api/v1/admin/place-license-candidates/999999:link",
              null,
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/place-license-candidates/{id}:reject",
              "/api/v1/admin/place-license-candidates/999999:reject",
              null,
              Permission.PLACE_EDIT),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/sync-runs",
              "/api/v1/admin/sync-runs",
              null,
              Permission.JOB_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/jobs/{job}:run",
              "/api/v1/admin/jobs/license:run",
              null,
              Permission.JOB_RUN),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/places/{publicId}/restrictions",
              "/api/v1/admin/places/zzzzzzzzzz/restrictions",
              null,
              Permission.RESTRICTION_READ),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/places/{publicId}/restrictions",
              "/api/v1/admin/places/zzzzzzzzzz/restrictions",
              "{\"kind\":\"ranking_excluded\",\"reasonCode\":\"business_load\"}",
              Permission.RESTRICTION_APPLY),
          new Row(
              HttpMethod.POST,
              "/api/{version}/admin/place-restrictions/{id}:end",
              "/api/v1/admin/place-restrictions/999999:end",
              null,
              Permission.RESTRICTION_APPLY),
          new Row(
              HttpMethod.GET,
              "/api/{version}/admin/dashboard",
              "/api/v1/admin/dashboard",
              null,
              Permission.DASHBOARD_READ));

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  @Test
  void tableCoversEveryAdminEndpointWithItsPermission() {
    Map<String, Permission> actual = new TreeMap<>();
    mappings
        .getHandlerMethods()
        .forEach((info, handler) -> {
          RequiresPermission required =
              AnnotatedElementUtils.findMergedAnnotation(
                  handler.getMethod(), RequiresPermission.class);
          if (required == null) {
            return;
          }
          for (String path : info.getPatternValues()) {
            info.getMethodsCondition()
                .getMethods()
                .forEach(method -> actual.put(method + " " + path, required.value()));
          }
        });
    Map<String, Permission> table = new TreeMap<>();
    ROWS.forEach(row -> table.put(row.endpoint(), row.permission()));

    assertThat(table).isEqualTo(actual);
  }

  @Test
  void everyAdminEndpointAnswersEachKindOfUser() {
    Cookie oneFactor = logins.login(mvc, logins.createOperator("owner"));
    Cookie noPermission = logins.twoFactorLogin(mvc, logins.createOperator(role(Set.of())));
    Map<Permission, Cookie> granted = new HashMap<>();

    for (Row row : ROWS) {
      MvcTestResult anonymous = call(row, null);
      assertThat(anonymous.getResponse().getStatus()).as("비회원 %s", row.endpoint()).isIn(401, 403);
      if (anonymous.getResponse().getStatus() == 403) {
        assertThat(anonymous).bodyJson().extractingPath("$.code").isEqualTo("CSRF_INVALID");
      }

      assertThat(call(row, oneFactor))
          .as("2단계 전 %s", row.endpoint())
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("MFA_REQUIRED");

      assertThat(call(row, noPermission))
          .as("권한 없음 %s", row.endpoint())
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("PERMISSION_DENIED");

      Cookie withPermission =
          granted.computeIfAbsent(
              row.permission(),
              permission ->
                  logins.twoFactorLogin(mvc, logins.createOperator(role(Set.of(permission)))));
      assertThat(call(row, withPermission).getResponse().getStatus())
          .as("권한 있음 %s", row.endpoint())
          .isNotIn(401, 403);
    }
  }

  private MvcTestResult call(Row row, Cookie session) {
    if (row.body() != null && row.body().startsWith(MULTIPART)) {
      // 파일 올리기(multipart/form-data)는 file 한 부분에 본문을 담는다.
      var upload =
          mvc.post()
              .uri(row.uri())
              .multipart()
              .file(
                  new org.springframework.mock.web.MockMultipartFile(
                      "file",
                      "matrix.csv",
                      "text/csv",
                      row.body()
                          .substring(MULTIPART.length())
                          .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
      if (session != null) {
        upload =
            upload.cookie(session).header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, session));
      }
      return upload.exchange();
    }
    var request = mvc.method(row.method()).uri(row.uri()).header("If-Match", "\"matrix\"");
    if (session != null) {
      request =
          request.cookie(session).header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, session));
    }
    if (row.body() != null) {
      // 고치기(PATCH)는 JSON Merge Patch(API 명세서 3.2).
      request =
          request
              .contentType(
                  (row.method() == HttpMethod.PATCH)
                      ? MediaType.parseMediaType("application/merge-patch+json")
                      : MediaType.APPLICATION_JSON)
              .content(row.body());
    }
    return request.exchange();
  }

  /** 주어진 권한만 가진 역할을 만든다. */
  private String role(Set<Permission> permissions) {
    var code = new StringBuilder("matrix_");
    for (int i = 0; i < 10; i++) {
      code.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
    }
    jdbc.update("insert into app.roles (code, name) values (?, '시험표')", code.toString());
    for (Permission permission : permissions) {
      jdbc.update(
          "insert into app.role_permissions (role_code, permission) values (?, ?)",
          code.toString(),
          permission.value());
    }
    return code.toString();
  }
}
