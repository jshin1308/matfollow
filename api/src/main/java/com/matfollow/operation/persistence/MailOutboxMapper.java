package com.matfollow.operation.persistence;

import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.jspecify.annotations.Nullable;

/** 메일 발송함({@code app.mail_outbox}, 트랜잭션 아웃박스). 업무와 같은 트랜잭션에서 넣고, 보내기는 발송 작업이 한다(F-13). */
@Mapper
public interface MailOutboxMapper {

  /** 지금 보낼 메일 한 통을 넣는다. {@code payloadJson}은 템플릿에 넣을 값(JSON 글자). */
  int enqueue(
      @Param("template") String template,
      @Param("toEmail") String toEmail,
      @Param("payloadJson") String payloadJson);

  /** 보낼 때가 된 메일을 잠가 가져온다. 다른 작업이 잠근 행은 건너뛴다({@code for update skip locked}). */
  List<MailOutboxRow> claimDue(@Param("limit") int limit);

  /** 게시된 가장 높은 판의 템플릿. 없으면 null. */
  @Nullable MessageTemplateRow findTemplate(@Param("code") String code, @Param("lang") String lang);

  void markSent(@Param("id") long id, @Param("templateId") long templateId);

  void markRetry(
      @Param("id") long id,
      @Param("attempts") int attempts,
      @Param("nextAttemptAt") Instant nextAttemptAt,
      @Param("failed") boolean failed,
      @Param("error") String error);

  /** 보낸 지 5일이 지난(POL-PRIV-04) 행을 지운다. */
  int purgeSent();

  /** 운영 화면 목록(최근부터). 받는 주소는 화면에서 가린다. */
  List<MailOutboxRow> findPage(
      @Param("status") @Nullable String status,
      @Param("afterId") @Nullable Long afterId,
      @Param("limit") int limit);

  @Nullable MailOutboxRow find(@Param("id") long id);

  /** 실패한 메일을 다시 대기로 돌린다. 실패 상태가 아니면 0. */
  int retry(@Param("id") long id);

  /** 개인정보 삭제 요청: 이 주소로 아직 보내지 않은 메일을 지운다. 처리 결과를 알리는 회신({@code inquiry_reply})은 남긴다. */
  int deleteQueuedTo(@Param("email") String email);
}
