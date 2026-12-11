package com.matfollow.content.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 일괄 등록 한 번({@code app.import_runs}). {@code status}는 진행 중인데 10분 넘게 진척이 없으면 {@code failed}로 계산해
 * 읽는다(서버 재시작 등).
 */
public record ImportRunRow(
    long id,
    String fileName,
    String status,
    int totalRows,
    int doneRows,
    int failedRows,
    String createdByPublicId,
    Instant createdAt,
    @Nullable Instant finishedAt) {}
