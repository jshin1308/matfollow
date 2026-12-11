package com.matfollow.content.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 채널 한 행({@code app.channels})과 대표 출연자. */
public record ChannelRow(
    long id,
    String platformCode,
    @Nullable String externalId,
    @Nullable String handle,
    String name,
    @Nullable String ownerPersonPublicId,
    @Nullable String ownerPersonName,
    @Nullable Instant deletedAt,
    Instant updatedAt) {}
