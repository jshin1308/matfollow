package com.matfollow.operation.mail;

/** 메일 한 통을 보낸다. 실패하면 예외를 던지고, 발송 작업이 다시 시도한다. */
public interface MailSender {

  void send(String to, String subject, String textBody);
}
