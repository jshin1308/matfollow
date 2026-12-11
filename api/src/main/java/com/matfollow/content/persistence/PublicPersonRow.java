package com.matfollow.content.persistence;

import java.time.Instant;

/**
 * 출연자. {@code ownerId}는 묶는 대상(콘텐츠 번호 등), 출연자 페이지에서는 0. {@code visibility}는 public·noindex·hidden.
 */
public record PublicPersonRow(
    long ownerId,
    long id,
    String publicId,
    String slug,
    String name,
    String visibility,
    Instant updatedAt) {}
