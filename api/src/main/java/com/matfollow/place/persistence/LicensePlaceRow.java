package com.matfollow.place.persistence;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 인허가 식당 한 행({@code app.license_places})과 이미 연결된 우리 가게. */
public record LicensePlaceRow(
    String mgmtNo,
    String serviceCode,
    String name,
    @Nullable String roadAddress,
    @Nullable String jibunAddress,
    @Nullable String categoryName,
    boolean open,
    @Nullable String statusName,
    @Nullable LocalDate closedOn,
    @Nullable Double longitude,
    @Nullable Double latitude,
    @Nullable String linkedPlacePublicId) {}
