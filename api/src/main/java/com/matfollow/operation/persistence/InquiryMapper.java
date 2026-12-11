package com.matfollow.operation.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.jspecify.annotations.Nullable;

/** 제보·문의({@code app.inquiries}). */
@Mapper
public interface InquiryMapper {

  /** 서비스 전체 한도: {@code since} 뒤에 접수한 건수(F-11 3단계). */
  int countSince(@Param("since") Instant since);

  /** 지우지 않았고 좌표가 있는 가게의 내부 번호. 없으면 null. */
  @Nullable Long findPlaceId(@Param("publicId") String publicId);

  /** 금지어 목록({@code kind})의 낱말이 글에 들어 있는지(대소문자 무시). */
  boolean containsBlockedTerm(@Param("kind") String kind, @Param("text") String text);

  long insert(
      @Param("placeId") @Nullable Long placeId,
      @Param("requesterType") String requesterType,
      @Param("typeCode") String typeCode,
      @Param("body") String body,
      @Param("linkUrl") @Nullable String linkUrl,
      @Param("replyEmail") @Nullable String replyEmail,
      @Param("purgeOn") @Nullable LocalDate purgeOn,
      @Param("privacyKind") @Nullable String privacyKind,
      @Param("status") String status,
      @Param("dueOn") LocalDate dueOn,
      @Param("adminMemo") @Nullable String adminMemo);

  /** 본인 확인. 이미 확인했으면 그대로 둔다. 문의가 없으면 0. */
  int markVerified(@Param("id") long id);

  List<InquiryRow> findPage(
      @Param("status") @Nullable String status,
      @Param("typeCode") @Nullable String typeCode,
      @Param("overdueOn") @Nullable LocalDate overdueOn,
      @Param("afterId") @Nullable Long afterId,
      @Param("limit") int limit);

  @Nullable InquiryRow find(@Param("id") long id);

  @Nullable InquiryRow lock(@Param("id") long id);

  int update(
      @Param("id") long id,
      @Param("status") String status,
      @Param("adminMemo") @Nullable String adminMemo,
      @Param("handledBy") UUID handledBy,
      @Param("purgeOn") @Nullable LocalDate purgeOn);

  /** 개인정보 삭제 요청: 이 주소의 회신 이메일을 모두 지운다(F-12 5단계). */
  int clearReplyEmail(@Param("email") String email);

  /** 매일 정리: 보관 날짜가 지난 회신 이메일을 지운다(POL-PRIV-04). */
  int purgeReplyEmails(@Param("today") LocalDate today);

  /** 개인정보 열람 요청: 이 회신 이메일로 받은 문의 모두(F-12 4단계). */
  List<InquiryRow> findByEmail(@Param("email") String email);
}
