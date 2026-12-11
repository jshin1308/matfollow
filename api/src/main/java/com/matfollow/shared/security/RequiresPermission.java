package com.matfollow.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 운영 API에 필요한 권한(F-15, API 명세서 9·10장). Spring Security 메서드 보안({@code @PreAuthorize})으로 요청마다 확인하고,
 * 권한이 없으면 403 {@code PERMISSION_DENIED}다. 권한은 요청마다 DB에서 읽은 운영자 정보로 판단한다(FR-AUTH-04).
 *
 * <p>운영 API에는 이 주석이 꼭 있어야 한다. 본인 것만 다루는 API(내 정보, 내 패스키)만 예외이고, 시험({@code
 * AdminEndpointInventoryTests}, {@code AdminPermissionMatrixTests})이 지킨다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("@operatorPermissions.has('{value}')")
public @interface RequiresPermission {

  Permission value();
}
