package com.matfollow.place.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 정기 작업 실행 기록({@code app.sync_runs}). */
public record SyncRunRow(
    long id,
    String job,
    Instant startedAt,
    @Nullable Instant finishedAt,
    @Nullable Integer insertedCount,
    @Nullable Integer updatedCount,
    @Nullable Integer closedCount,
    String status,
    @Nullable String error) {}
