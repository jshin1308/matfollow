package com.matfollow.place.persistence;

import java.time.LocalTime;
import org.jspecify.annotations.Nullable;

/** 영업시간 한 행({@code app.place_hours}). 요일은 ISO 8601(1=월~7=일). */
public record PlaceHourRow(
    int weekday,
    @Nullable LocalTime opensAt,
    @Nullable LocalTime closesAt,
    boolean closesNextDay,
    boolean dayOff,
    @Nullable String memo) {}
