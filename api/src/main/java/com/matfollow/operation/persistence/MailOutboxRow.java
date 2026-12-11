package com.matfollow.operation.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 발송함 한 행. {@code payload}는 JSON 글자. */
public record MailOutboxRow(
    long id,
    String template,
    String toEmail,
    String payload,
    String status,
    int attempts,
    Instant nextAttemptAt,
    @Nullable Instant sentAt,
    @Nullable String lastError,
    Instant createdAt) {}
