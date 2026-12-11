package com.matfollow.place.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** 가게 기본 정보 고치기. 모든 칸을 새 값으로 쓴다(서비스가 이전 값과 합친다). */
public record PlaceUpdate(
    long id,
    String slug,
    String name,
    @Nullable String adminArea,
    @Nullable String locality,
    @Nullable String sigunguCode,
    String address,
    @Nullable Double longitude,
    @Nullable Double latitude,
    @Nullable String coordSource,
    @Nullable String businessType,
    @Nullable String foodGroup,
    @Nullable Instant verifiedAt,
    @Nullable LocalDate ownerChangedOn,
    UUID updatedBy) {}
