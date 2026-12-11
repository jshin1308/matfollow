package com.matfollow.content.persistence;

import org.jspecify.annotations.Nullable;

/** 일괄 등록의 행별 결과({@code app.import_run_rows}). 행 번호는 머리글 다음 줄이 2다(스프레드시트 줄 번호와 같게). */
public record ImportRowResult(
    int rowNo,
    String status,
    @Nullable String message,
    @Nullable String mediaPublicId,
    @Nullable Long visitId) {}
