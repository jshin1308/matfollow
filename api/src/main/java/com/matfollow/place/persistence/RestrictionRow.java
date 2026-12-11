package com.matfollow.place.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 노출 조치 한 건({@code app.place_restrictions}). */
public record RestrictionRow(
    long id,
    long placeId,
    String kind,
    String reasonCode,
    @Nullable Long inquiryId,
    Instant startsAt,
    @Nullable Instant endsAt,
    @Nullable String approvedByPublicId,
    @Nullable String endedByPublicId,
    Instant createdAt) {}
