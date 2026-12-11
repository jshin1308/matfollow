package com.matfollow.content.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 사이트맵 한 줄. {@code kind}는 place·person·media·area, {@code slug}는 가게·출연자만. */
public record SitemapRow(
    String kind, String id, @Nullable String slug, @Nullable Instant lastModified) {}
