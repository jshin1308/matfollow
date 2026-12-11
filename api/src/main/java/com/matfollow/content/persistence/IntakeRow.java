package com.matfollow.content.persistence;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** 입력 대기열 한 행({@code app.intake_queue}). 입력 중 표시는 30분이 지나면 없는 것으로 본다(FR-ADMIN-05). */
public record IntakeRow(
    long id,
    String url,
    @Nullable String platformCode,
    @Nullable String externalId,
    String status,
    String source,
    String submittedByPublicId,
    @Nullable UUID claimedBy,
    @Nullable String claimedByPublicId,
    @Nullable String claimedByNickname,
    @Nullable Instant claimedAt,
    @Nullable String mediaPublicId,
    Instant createdAt,
    Instant updatedAt) {}
