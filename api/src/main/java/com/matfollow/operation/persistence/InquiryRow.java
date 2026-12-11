package com.matfollow.operation.persistence;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 문의 한 건({@code app.inquiries}). 가게와 처리한 운영자는 공개 번호로 붙인다. */
public record InquiryRow(
    long id,
    @Nullable String placePublicId,
    @Nullable String placeName,
    String requesterType,
    String typeCode,
    String body,
    @Nullable String linkUrl,
    @Nullable String replyEmail,
    @Nullable String privacyKind,
    @Nullable Instant verifiedAt,
    String status,
    @Nullable LocalDate dueOn,
    @Nullable String adminMemo,
    @Nullable String handledByPublicId,
    Instant createdAt,
    Instant updatedAt) {}
