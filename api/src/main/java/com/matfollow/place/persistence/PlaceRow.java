package com.matfollow.place.persistence;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 가게 한 행({@code app.places}). 좌표는 경도·위도로 풀어 읽는다. */
public record PlaceRow(
    long id,
    String publicId,
    String slug,
    String source,
    @Nullable String licenseMgmtNo,
    String name,
    String countryCode,
    @Nullable String adminArea,
    @Nullable String locality,
    @Nullable String sigunguCode,
    String address,
    @Nullable Double longitude,
    @Nullable Double latitude,
    @Nullable String coordSource,
    String timezone,
    @Nullable String businessType,
    @Nullable String foodGroup,
    String status,
    @Nullable String statusSource,
    @Nullable LocalDate closedOn,
    @Nullable Instant verifiedAt,
    @Nullable LocalDate ownerChangedOn,
    @Nullable Instant deletedAt,
    Instant createdAt,
    Instant updatedAt) {}
