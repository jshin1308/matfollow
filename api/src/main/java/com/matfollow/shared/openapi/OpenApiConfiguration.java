package com.matfollow.shared.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.servers.Server;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.JsonNode;

/**
 * 코드에서 만드는 OpenAPI 3.1 문서의 공통 부분(API 명세서 12장, 결정 기록 0014).
 *
 * <ul>
 *   <li>문서 정보와 운영 주소({@code https://www.matfollow.com}). 경로는 {@code /api/v1/…}로 나온다.
 *   <li>오류 형식 {@code Problem}(RFC 9457 + {@code code}, {@code traceId}, {@code errors})과, 모든 동작의
 *       {@code default} 응답으로 그 형식을 적는다.
 *   <li>동작의 태그는 컨트롤러가 속한 모듈 이름({@code place}, {@code content}, {@code operation})이다.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {

  static final String PROBLEM = "Problem";
  static final String PROBLEM_JSON = "application/problem+json";
  private static final String MODULE_ROOT = "com.matfollow.";

  static {
    // 형식이 바깥 표준으로 정해진 JSON(예: WebAuthn)을 그대로 주고받는 필드는 빈 스키마 대신 "object"로 적는다.
    SpringDocUtils.getConfig()
        .replaceWithSchema(JsonNode.class, new JsonSchema().types(Set.of("object")));
  }

  @Bean
  OpenAPI matfollowOpenApi() {
    return new OpenAPI()
        .info(
            new Info().title("맛팔로우 API").version("1").description("유튜버가 다녀간 맛집을 지도에서 찾는 서비스의 API"))
        .servers(List.of(new Server().url("https://www.matfollow.com")));
  }

  /**
   * 응답 스키마의 모든 속성을 required로 적는다. 응답은 값이 없어도 필드를 빼지 않고 null로 주기 때문이다(API 명세서 4.1). null이 될 수 있는 속성은
   * {@code @Nullable}로 표시하고 문서에는 {@code type: [..., "null"]}로 나온다.
   */
  @Bean
  OpenApiCustomizer responseFieldsAlwaysPresent() {
    return openApi -> {
      if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
        return;
      }
      Map<String, Schema> schemas = openApi.getComponents().getSchemas();
      Set<String> responseSchemas = new LinkedHashSet<>();
      Deque<String> pending = new ArrayDeque<>();
      openApi
          .getPaths()
          .values()
          .forEach(path ->
              path.readOperations()
                  .forEach(operation -> {
                    if (operation.getResponses() != null) {
                      operation
                          .getResponses()
                          .values()
                          .forEach(response -> {
                            if (response.getContent() != null) {
                              response
                                  .getContent()
                                  .values()
                                  .forEach(media -> collectRefs(media.getSchema(), pending));
                            }
                          });
                    }
                  }));
      while (!pending.isEmpty()) {
        String name = pending.pop();
        Schema<?> schema = schemas.get(name);
        // Problem은 Spring ProblemDetail이 빈 필드를 빼므로 명세서의 required(type, title, status, code)를 그대로
        // 둔다.
        if (PROBLEM.equals(name)) {
          continue;
        }
        if (schema != null && responseSchemas.add(name) && schema.getProperties() != null) {
          schema.getProperties().values().forEach(property -> collectRefs(property, pending));
          schema.setRequired(new ArrayList<>(new TreeSet<>(schema.getProperties().keySet())));
        }
      }
    };
  }

  private static void collectRefs(Schema<?> schema, Deque<String> pending) {
    if (schema == null) {
      return;
    }
    if (schema.get$ref() != null) {
      pending.push(schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1));
    }
    collectRefs(schema.getItems(), pending);
    for (List<Schema> group :
        Arrays.asList(schema.getAllOf(), schema.getOneOf(), schema.getAnyOf())) {
      if (group != null) {
        group.forEach(member -> collectRefs(member, pending));
      }
    }
  }

  /** 오류 형식(Problem)을 더하고 모든 동작에 오류 응답으로 적는다. 화면의 API 타입이 오류 형식도 알게 된다. */
  @Bean
  OpenApiCustomizer problemResponses() {
    return openApi -> {
      if (openApi.getComponents() == null) {
        openApi.setComponents(new Components());
      }
      openApi.getComponents().addSchemas(PROBLEM, problemSchema());
      openApi
          .getPaths()
          .values()
          .forEach(path ->
              path.readOperations()
                  .forEach(operation -> {
                    ApiResponses responses = operation.getResponses();
                    if (responses == null) {
                      responses = new ApiResponses();
                      operation.setResponses(responses);
                    }
                    responses.addApiResponse("default", problemResponse());
                  }));
    };
  }

  /** 동작 태그 = 컨트롤러의 모듈(com.matfollow.<모듈>.web). */
  @Bean
  OperationCustomizer moduleTag() {
    return (Operation operation, org.springframework.web.method.HandlerMethod handler) -> {
      String packageName = handler.getBeanType().getPackageName();
      if (packageName.startsWith(MODULE_ROOT)) {
        String module = packageName.substring(MODULE_ROOT.length()).split("\\.")[0];
        operation.setTags(List.of(module));
      }
      return operation;
    };
  }

  private static ApiResponse problemResponse() {
    return new ApiResponse()
        .description("오류(RFC 9457 Problem Details). 화면은 code로 문구를 고른다.")
        .content(
            new Content()
                .addMediaType(
                    PROBLEM_JSON,
                    new MediaType()
                        .schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM))));
  }

  private static Schema<?> problemSchema() {
    var fieldProblem =
        new ObjectSchema()
            .addProperty("field", string("요청 JSON 경로(예: items[0].name)"))
            .addProperty("code", string("검증 종류(REQUIRED, SIZE, PATTERN, EMAIL, RANGE 등)"))
            .required(List.of("field", "code"));
    return new ObjectSchema()
        .description("오류 응답(RFC 9457). 확장 필드 code·traceId·errors를 더했다.")
        .addProperty("type", string("문제 종류 URI").format("uri"))
        .addProperty("title", string("사람이 읽는 제목(개발·로그용)"))
        .addProperty(
            "status", new Schema<Integer>().types(Set.of("integer")).description("HTTP 상태"))
        .addProperty("detail", nullableString("사람이 읽는 설명(개발·로그용)"))
        .addProperty("instance", nullableString("요청 경로"))
        .addProperty(
            "code", string("안정된 오류 코드(대문자 snake_case)").examples(List.of("VALIDATION_FAILED")))
        .addProperty("traceId", nullableString("W3C 추적 번호. 같은 값이 서버 로그에 있다"))
        .addProperty(
            "errors",
            new ArraySchema().items(fieldProblem).description("입력 오류 목록(400 VALIDATION_FAILED일 때)"))
        .required(List.of("type", "title", "status", "code"));
  }

  private static Schema<String> string(String description) {
    Schema<String> schema = new Schema<>();
    return schema.types(Set.of("string")).description(description);
  }

  private static Schema<String> nullableString(String description) {
    Schema<String> schema = new Schema<>();
    return schema.types(new LinkedHashSet<>(List.of("string", "null"))).description(description);
  }
}
