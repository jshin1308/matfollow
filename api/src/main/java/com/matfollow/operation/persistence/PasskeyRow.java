package com.matfollow.operation.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 운영자의 패스키 한 개({@code auth.user_credentials}). 공개키·서명 횟수 같은 검증 값은 Spring Security가 다루고 여기서는 읽지 않는다.
 *
 * @param credentialId 자격 증명 번호(base64url)
 * @param label 운영자가 붙인 이름
 * @param created 등록 시각
 * @param lastUsed 마지막 인증 시각. 등록한 뒤 쓰지 않았으면 null
 */
public record PasskeyRow(
    String credentialId, String label, Instant created, @Nullable Instant lastUsed) {}
