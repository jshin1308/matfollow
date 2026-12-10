package com.matfollow.operation.persistence;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 운영자 초대 한 행({@code app.admin_invitations})과 역할 이름, 만든 사람. {@code status}는 DB가 지금 시각으로 계산한다: {@code
 * pending}·{@code accepted}·{@code revoked}·{@code expired}.
 */
public record InvitationRow(
    long id,
    String roleCode,
    String roleName,
    String nickname,
    UUID createdBy,
    String createdByPublicId,
    String status,
    Instant createdAt,
    Instant expiresAt,
    @Nullable Instant acceptedAt,
    @Nullable String acceptedPublicId,
    @Nullable Instant revokedAt,
    Instant updatedAt) {}
