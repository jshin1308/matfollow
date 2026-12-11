package com.matfollow.place.persistence;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 영업 상태 이력 한 행({@code app.place_status_events}). */
public record PlaceStatusEventRow(
    long id,
    String status,
    String source,
    LocalDate observedOn,
    @Nullable String evidence,
    @Nullable String createdByPublicId,
    Instant createdAt) {}
