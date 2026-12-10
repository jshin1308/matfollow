package com.matfollow.operation.persistence;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** 관리자 지정 한 행({@code app.admins})과 회원·역할 이름. */
public record AdminRow(
    long id,
    UUID userId,
    String publicId,
    String nickname,
    String roleCode,
    String roleName,
    Instant startsAt,
    @Nullable Instant endsAt,
    Instant updatedAt) {}
