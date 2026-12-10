package com.matfollow.operation.persistence;

import java.util.UUID;

/** 지금 활성인 운영자: 회원과 지금 유효한 관리자 지정의 역할. */
public record OperatorRow(
    UUID userId, String publicId, String nickname, String roleCode, String roleName) {}
