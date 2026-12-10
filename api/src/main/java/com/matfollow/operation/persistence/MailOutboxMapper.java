package com.matfollow.operation.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 메일 발송함({@code app.mail_outbox}, 트랜잭션 아웃박스). 업무와 같은 트랜잭션에서 넣고, 보내기는 발송 작업이 한다. */
@Mapper
public interface MailOutboxMapper {

  /** 지금 보낼 메일 한 통을 넣는다. {@code payloadJson}은 템플릿에 넣을 값(JSON 글자). */
  int enqueue(
      @Param("template") String template,
      @Param("toEmail") String toEmail,
      @Param("payloadJson") String payloadJson);
}
