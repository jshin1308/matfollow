package com.matfollow.operation.application;

import java.util.List;
import java.util.UUID;

/**
 * 지금 활성인 운영자와 그 권한. 요청마다 DB에서 읽는다(FR-AUTH-04).
 *
 * @param permissions 권한 이름({@code 자원.동작}) 정렬 목록. 소유자는 코드의 모든 권한
 */
public record OperatorProfile(
    UUID userId,
    String publicId,
    String nickname,
    String roleCode,
    String roleName,
    List<String> permissions) {}
