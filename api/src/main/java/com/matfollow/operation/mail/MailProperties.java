package com.matfollow.operation.mail;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 메일 발송 설정({@code matfollow.mail}, 설계 문서 F-13).
 *
 * @param provider {@code log}(로컬·시험: 보내지 않고 로그에 제목만) 또는 {@code ses}(배포: Amazon SES v2)
 * @param from 보내는 주소(SES에서 인증한 도메인의 주소)
 * @param region SES 리전
 */
@Validated
@ConfigurationProperties("matfollow.mail")
public record MailProperties(
    @NotNull @DefaultValue("log") Provider provider,
    @NotBlank @DefaultValue("no-reply@mail.matfollow.com") String from,
    @NotBlank @DefaultValue("ap-northeast-2") String region) {

  public enum Provider {
    LOG,
    SES
  }
}
