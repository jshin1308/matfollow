package com.matfollow.place.application;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 원본에서 받아 다듬은 인허가 한 행. 좌표는 원본 그대로(EPSG:5174 중부원점 TM)이고 DB가 위경도로 바꾼다(FR-DATA-01).
 *
 * @param sourceUpdatedAt 원본의 데이터 갱신 시점. 같으면 다시 쓰지 않는다
 */
public record LicenseRecord(
    String mgmtNo,
    String serviceCode,
    String name,
    @Nullable String roadAddress,
    @Nullable String jibunAddress,
    @Nullable String categoryName,
    boolean open,
    @Nullable String statusName,
    @Nullable LocalDate licensedOn,
    @Nullable LocalDate closedOn,
    @Nullable Double x,
    @Nullable Double y,
    @Nullable Instant sourceUpdatedAt) {}
