package com.matfollow.content.persistence;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 공개 가게 한 곳(결정 기록 0031의 공개 판정을 거친 행). 목록·핀·상세가 같은 모양을 쓴다. {@code visitCount}는 공개 근거 수, {@code
 * rankingExcluded}는 지금 유효한 순위 제외 조치가 있음, {@code indexable}은 검색 노출 기준(POL-DISP-04)을 채움.
 */
public record PublicPlaceRow(
    long id,
    String publicId,
    String slug,
    String name,
    String address,
    double longitude,
    double latitude,
    String status,
    @Nullable LocalDate closedOn,
    @Nullable String foodGroup,
    @Nullable String adminArea,
    @Nullable String locality,
    @Nullable String sigunguCode,
    String timezone,
    @Nullable Instant verifiedAt,
    @Nullable LocalDate ownerChangedOn,
    int visitCount,
    boolean rankingExcluded,
    boolean indexable) {}
