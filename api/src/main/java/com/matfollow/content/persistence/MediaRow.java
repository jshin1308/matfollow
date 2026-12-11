package com.matfollow.content.persistence;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 콘텐츠 한 행({@code app.media_items})과 채널·프로그램 이름, 근거 수. */
public record MediaRow(
    long id,
    String publicId,
    String platformCode,
    long channelId,
    String channelName,
    @Nullable Long programId,
    @Nullable String programName,
    @Nullable String externalId,
    String url,
    @Nullable String title,
    LocalDate publishedOn,
    boolean sponsored,
    @Nullable String sponsorNote,
    String linkStatus,
    String status,
    @Nullable String skipReason,
    @Nullable String skipNote,
    int draftVisits,
    int publishedVisits,
    @Nullable Instant deletedAt,
    Instant createdAt,
    Instant updatedAt) {}
