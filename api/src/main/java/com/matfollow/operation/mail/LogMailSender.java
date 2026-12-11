package com.matfollow.operation.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 로컬·시험용: 보내지 않고 제목만 로그에 남긴다(받는 주소와 본문은 남기지 않음). */
final class LogMailSender implements MailSender {

  private static final Logger log = LoggerFactory.getLogger(LogMailSender.class);

  @Override
  public void send(String to, String subject, String textBody) {
    log.info("메일을 보낸 것으로 처리했습니다(로그 발송): {}", subject);
  }
}
