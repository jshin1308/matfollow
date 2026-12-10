package com.matfollow.operation.persistence;

import java.util.UUID;

/** 소셜 계정 연결과 그 회원의 상태. */
public record IdentityUserRow(long identityId, UUID userId, String publicId, String userStatus) {}
