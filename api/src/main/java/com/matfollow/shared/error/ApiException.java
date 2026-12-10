package com.matfollow.shared.error;

/** 업무 오류. {@link ApiExceptionHandler}가 {@link ProblemCode}의 상태와 코드로 응답한다. */
public class ApiException extends RuntimeException {

  private final ProblemCode code;

  /**
   * @param code 오류 코드
   * @param detail 사람이 읽는 설명(개발·로그용). 응답에 그대로 나가므로 내부 정보를 넣지 않는다.
   */
  public ApiException(ProblemCode code, String detail) {
    super(detail);
    this.code = code;
  }

  public ProblemCode code() {
    return code;
  }
}
