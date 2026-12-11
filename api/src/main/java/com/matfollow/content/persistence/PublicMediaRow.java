package com.matfollow.content.persistence;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 공개 콘텐츠(영상) 한 편. */
public record PublicMediaRow(
    long id,
    String publicId,
    String platformCode,
    @Nullable String externalId,
    String url,
    @Nullable String title,
    LocalDate publishedOn,
    boolean sponsored,
    String linkStatus,
    String channelName,
    @Nullable String channelHandle,
    @Nullable String programName,
    Instant updatedAt) {}
