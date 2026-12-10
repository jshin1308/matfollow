package com.matfollow.operation.persistence;

import java.util.UUID;

/** 로그인에 쓰인 소셜 계정과 그 회원. */
public record OperatorIdentityRow(long identityId, UUID userId, String publicId) {}
