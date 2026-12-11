package com.matfollow.content.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 근거 한 행({@code app.visits})과 가게·콘텐츠 정보. */
public record VisitRow(
    long id,
    long mediaItemId,
    String mediaPublicId,
    long placeId,
    String placePublicId,
    String placeName,
    String placeAddress,
    @Nullable Integer sceneSec,
    @Nullable String summary,
    @Nullable String note,
    String status,
    @Nullable String skipReason,
    @Nullable Instant publishedAt,
    @Nullable Instant deletedAt,
    Instant updatedAt) {}
