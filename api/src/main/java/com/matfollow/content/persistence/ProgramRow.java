package com.matfollow.content.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 프로그램 한 행({@code app.programs})과 채널 이름. */
public record ProgramRow(
    long id,
    long channelId,
    String channelName,
    String name,
    @Nullable Instant deletedAt,
    Instant updatedAt) {}
