package com.matfollow.operation.mail;

import java.time.Duration;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

/**
 * Amazon SES v2로 보낸다. 자격 증명은 AWS SDK 기본 공급자 체인(서버의 IAM 역할)에서 얻어 키를 두지 않는다(결정 기록 0005). 연결 2초·응답
 * 5초(설계 문서 F-13).
 */
final class SesMailSender implements MailSender, AutoCloseable {

  private final SesV2Client client;
  private final String from;

  SesMailSender(MailProperties properties) {
    this.client =
        SesV2Client.builder()
            .region(Region.of(properties.region()))
            .httpClient(
                UrlConnectionHttpClient.builder()
                    .connectionTimeout(Duration.ofSeconds(2))
                    .socketTimeout(Duration.ofSeconds(5))
                    .build())
            .build();
    this.from = properties.from();
  }

  @Override
  public void send(String to, String subject, String textBody) {
    client.sendEmail(
        SendEmailRequest.builder()
            .fromEmailAddress(from)
            .destination(Destination.builder().toAddresses(to).build())
            .content(
                EmailContent.builder()
                    .simple(
                        Message.builder()
                            .subject(utf8(subject))
                            .body(Body.builder().text(utf8(textBody)).build())
                            .build())
                    .build())
            .build());
  }

  private static Content utf8(String value) {
    return Content.builder().data(value).charset("UTF-8").build();
  }

  @Override
  public void close() {
    client.close();
  }
}
