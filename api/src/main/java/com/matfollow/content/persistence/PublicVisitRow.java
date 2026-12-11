package com.matfollow.content.persistence;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 공개 근거 한 건과 그 콘텐츠·채널. */
public record PublicVisitRow(
    long id,
    long placeId,
    long mediaId,
    String mediaPublicId,
    String platformCode,
    @Nullable String externalId,
    String url,
    @Nullable String title,
    LocalDate publishedOn,
    boolean sponsored,
    String linkStatus,
    String channelName,
    @Nullable String channelHandle,
    @Nullable Integer sceneSec,
    @Nullable String summary) {}
