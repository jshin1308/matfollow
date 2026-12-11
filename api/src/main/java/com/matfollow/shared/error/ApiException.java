package com.matfollow.shared.error;

import java.util.Map;

/** 업무 오류. {@link ApiExceptionHandler}가 {@link ProblemCode}의 상태와 코드로 응답한다. */
public class ApiException extends RuntimeException {

  private final ProblemCode code;
  private final Map<String, Object> properties;

  /**
   * @param code 오류 코드
   * @param detail 사람이 읽는 설명(개발·로그용). 응답에 그대로 나가므로 내부 정보를 넣지 않는다.
   */
  public ApiException(ProblemCode code, String detail) {
    this(code, detail, Map.of());
  }

  /**
   * @param properties 응답에 더할 필드(예: {@code existing}). 내부 정보를 넣지 않는다.
   */
  public ApiException(ProblemCode code, String detail, Map<String, Object> properties) {
    super(detail);
    this.code = code;
    this.properties = Map.copyOf(properties);
  }

  public Map<String, Object> properties() {
    return properties;
  }

  public ProblemCode code() {
    return code;
  }
}
