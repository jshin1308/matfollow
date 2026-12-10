package com.matfollow.operation.security;

import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 운영자 로그인 설정({@code matfollow.login.*}, F-14).
 *
 * <p>소셜 로그인 등록(클라이언트 번호·비밀·주소)은 Spring Boot 표준 {@code spring.security.oauth2.client.*}에 둔다.
 *
 * @param absoluteTimeout 로그인한 뒤 세션이 끝나는 시간(POL-AUTH-02 12시간). 유휴 만료 30분은 {@code
 *     server.servlet.session.timeout}
 * @param issuerUris 등록 이름별 OIDC 발급자. ID 토큰의 {@code iss}가 이 값과 같아야 한다. 시작할 때 공급자에 묻지 않으려고(Boot의
 *     {@code issuer-uri}는 시작 시 discovery를 부른다) 여기 적는다. Google은 Spring Security 기본값을 쓴다.
 */
@Validated
@ConfigurationProperties("matfollow.login")
public record LoginProperties(
    @NotNull @DefaultValue("12h") Duration absoluteTimeout,
    @NotNull @DefaultValue Map<String, URI> issuerUris) {}
