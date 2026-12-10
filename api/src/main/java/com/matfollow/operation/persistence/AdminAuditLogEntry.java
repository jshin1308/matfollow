package com.matfollow.operation.persistence;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 활동 기록 한 건(F-16). {@code clientIp}는 IP 글자({@code InetAddress#getHostAddress}), {@code detailJson}은
 * JSON 글자다.
 */
public record AdminAuditLogEntry(
    UUID adminId,
    String action,
    String targetTable,
    String targetId,
    @Nullable UUID subjectUserId,
    String clientIp,
    @Nullable String reason,
    @Nullable String detailJson) {}
