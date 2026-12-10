package com.matfollow.shared.openapi;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.TestcontainersConfiguration;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.context.WebApplicationContext;

/**
 * API 계약(OpenAPI 3.1 문서)을 코드에서 만들어 저장소의 {@code api/openapi/openapi.json}과 비교한다(결정 기록 0014).
 *
 * <p>API를 바꾸면 이 시험이 실패한다. 문서를 새로 쓰려면: {@code ./mvnw -pl api test -Dtest=OpenApiDocumentTests
 * -Dopenapi.update=true}. CI는 PR의 문서와 main의 문서를 oasdiff로 비교해 깨지는 변경을 막는다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OpenApiDocumentTests {

  static final Path COMMITTED = Path.of("openapi", "openapi.json");

  @Autowired WebApplicationContext context;

  MockMvcTester mvc;

  @BeforeEach
  void setUp() {
    // 시험 전용 컨트롤러가 없는 앱 그대로의 컨텍스트에서 문서를 만든다.
    mvc = MockMvcTester.from(context);
  }

  String generated() throws Exception {
    var result = mvc.get().uri("/v3/api-docs").exchange();
    assertThat(result).hasStatusOk();
    return result.getResponse().getContentAsString(StandardCharsets.UTF_8).strip() + "\n";
  }

  Map<String, Object> parse(String json) {
    return JsonParserFactory.getJsonParser().parseMap(json);
  }

  @Test
  void committedContractMatchesTheCode() throws Exception {
    String generated = generated();
    if (Boolean.getBoolean("openapi.update")) {
      Files.createDirectories(COMMITTED.getParent());
      Files.writeString(COMMITTED, generated, StandardCharsets.UTF_8);
    }

    assertThat(readCommitted())
        .as("API가 바뀌었습니다. -Dopenapi.update=true로 %s를 새로 만들어 함께 커밋하세요.", COMMITTED)
        .isEqualTo(generated);
  }

  @Test
  @SuppressWarnings("unchecked")
  void documentFollowsTheApiSpecificationSkeleton() throws Exception {
    var document = parse(generated());

    assertThat(document).containsEntry("openapi", "3.1.0");
    assertThat((Map<String, Object>) document.get("info"))
        .containsEntry("title", "맛팔로우 API")
        .containsEntry("version", "1");
    assertThat((List<Map<String, Object>>) document.get("servers"))
        .extracting(server -> server.get("url"))
        .containsExactly("https://www.matfollow.com");
    assertThat((Map<String, Object>) document.get("paths")).containsKey("/api/v1/site-settings");

    var schemas =
        (Map<String, Object>) ((Map<String, Object>) document.get("components")).get("schemas");
    var problem = (Map<String, Object>) schemas.get("Problem");
    assertThat((List<String>) problem.get("required"))
        .containsExactlyInAnyOrder("type", "title", "status", "code");
    assertThat((Map<String, Object>) problem.get("properties"))
        .containsKeys("type", "title", "status", "detail", "instance", "code", "traceId", "errors");
  }

  @Test
  @SuppressWarnings("unchecked")
  void everyOperationDocumentsTheProblemErrorFormat() throws Exception {
    var paths = (Map<String, Map<String, Map<String, Object>>>) parse(generated()).get("paths");

    paths.forEach((path, operations) ->
        operations.forEach((method, operation) -> {
          var responses = (Map<String, Map<String, Object>>) operation.get("responses");
          assertThat(responses).as("%s %s", method, path).containsKey("default");
          assertThat(responses.get("default").get("content").toString())
              .as("%s %s", method, path)
              .contains("application/problem+json")
              .contains("#/components/schemas/Problem");
        }));
  }

  @Test
  @SuppressWarnings("unchecked")
  void loginRequiredOperationsNameTheSessionScheme() throws Exception {
    var document = parse(generated());
    var schemes =
        (Map<String, Map<String, Object>>)
            ((Map<String, Object>) document.get("components")).get("securitySchemes");
    assertThat(schemes.get("session"))
        .containsEntry("type", "apiKey")
        .containsEntry("in", "cookie")
        .containsEntry("name", "__session");
    assertThat(schemes.get("csrf"))
        .containsEntry("type", "apiKey")
        .containsEntry("in", "header")
        .containsEntry("name", "X-XSRF-TOKEN");

    var paths = (Map<String, Map<String, Map<String, Object>>>) document.get("paths");
    assertThat(paths.get("/api/v1/admin/me").get("get").get("security").toString())
        .isEqualTo("[{session=[]}]");
    assertThat((List<Object>) paths.get("/api/v1/site-settings").get("get").get("security"))
        .isEmpty();
  }

  private static String readCommitted() throws IOException {
    return Files.exists(COMMITTED) ? Files.readString(COMMITTED, StandardCharsets.UTF_8) : "";
  }
}
