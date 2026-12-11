package com.matfollow.place.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 인허가 연결 후보와 비교할 두 쪽의 이름·주소({@code app.place_license_candidates}). */
public record LicenseCandidateRow(
    long id,
    long placeId,
    String placePublicId,
    String placeName,
    String placeAddress,
    String mgmtNo,
    String licenseName,
    @Nullable String licenseAddress,
    boolean licenseOpen,
    @Nullable String matchReason,
    String status,
    Instant createdAt) {}
