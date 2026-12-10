package com.matfollow.operation.command;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 일회용 관리 명령의 입력(환경 변수 {@code MATFOLLOW_COMMAND_*}). 값이 없으면 명령을 실행하지 않고 API로 뜬다.
 *
 * @param name 명령: {@code bootstrap-owner} 또는 {@code reset-passkeys}
 * @param provider 첫 소유자의 공급자({@code kakao}·{@code google})
 * @param subject 첫 소유자의 공급자 사용자 번호({@code sub}). 개인 식별 값이라 로그에 남기지 않는다
 * @param nickname 첫 소유자의 화면 이름
 * @param publicId 패스키를 초기화할 운영자의 공개 회원 번호
 * @param reason 패스키 초기화 사유(활동 기록)
 */
@ConfigurationProperties("matfollow.command")
public record CommandProperties(
    @Nullable String name,
    @Nullable String provider,
    @Nullable String subject,
    @Nullable String nickname,
    @Nullable String publicId,
    @Nullable String reason) {

  /** 명령 이름: 첫 소유자 만들기. */
  public static final String BOOTSTRAP_OWNER = "bootstrap-owner";

  /** 명령 이름: 패스키 초기화. */
  public static final String RESET_PASSKEYS = "reset-passkeys";
}
