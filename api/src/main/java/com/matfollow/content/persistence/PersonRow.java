package com.matfollow.content.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 출연자 한 행({@code app.people})과 공개 근거 수. */
public record PersonRow(
    long id,
    String publicId,
    String slug,
    String name,
    int publishedPlaces,
    @Nullable Instant deletedAt,
    Instant updatedAt) {}
