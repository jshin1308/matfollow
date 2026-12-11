package com.matfollow.operation.mail;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 메일 발송 부품. 발송 방식은 {@code matfollow.mail.provider}로 고른다. 예약 작업(발송·정리)을 켠다. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class MailConfiguration {

  @Bean
  MailSender mailSender(MailProperties properties) {
    return switch (properties.provider()) {
      case SES -> new SesMailSender(properties);
      case LOG -> new LogMailSender();
    };
  }
}
