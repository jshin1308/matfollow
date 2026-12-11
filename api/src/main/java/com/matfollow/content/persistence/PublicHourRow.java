package com.matfollow.content.persistence;

import java.time.LocalTime;
import org.jspecify.annotations.Nullable;

/** 영업시간 한 줄. 요일은 ISO(1=월 ~ 7=일). */
public record PublicHourRow(
    int weekday,
    @Nullable LocalTime opensAt,
    @Nullable LocalTime closesAt,
    boolean closesNextDay,
    boolean dayOff,
    @Nullable String memo) {}
