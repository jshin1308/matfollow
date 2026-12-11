package com.matfollow.content.persistence;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** 새 콘텐츠. */
public record MediaInsert(
    String publicId,
    String platformCode,
    long channelId,
    @Nullable Long programId,
    String externalId,
    String url,
    @Nullable String title,
    LocalDate publishedOn,
    boolean sponsored,
    @Nullable String sponsorNote,
    UUID createdBy) {}
