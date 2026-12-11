package com.matfollow.place.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 관리자 가게 목록 한 줄. {@code publishedVisits}는 공개 근거 수. */
public record PlaceListRow(
    long id,
    String publicId,
    String name,
    String address,
    String status,
    String source,
    @Nullable Instant verifiedAt,
    @Nullable Instant deletedAt,
    int publishedVisits,
    Instant updatedAt) {}
