package com.matfollow.place.persistence;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** 새 가게. 좌표는 경도·위도(WGS84). */
public record PlaceInsert(
    String publicId,
    String slug,
    String source,
    @Nullable String licenseMgmtNo,
    String name,
    @Nullable String adminArea,
    @Nullable String locality,
    @Nullable String sigunguCode,
    String address,
    @Nullable Double longitude,
    @Nullable Double latitude,
    @Nullable String coordSource,
    @Nullable String businessType,
    UUID createdBy) {}
