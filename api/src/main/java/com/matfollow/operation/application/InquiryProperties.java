package com.matfollow.operation.application;

import jakarta.validation.constraints.Min;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 제보·문의 설정({@code matfollow.inquiry}, 설계 문서 F-11·F-12).
 *
 * @param hourlyLimit 서비스 전체 한 시간 접수 한도(F-11 3단계). 넘으면 429
 * @param minimumElapsed 화면을 연 뒤 이보다 빨리 보내면 봇으로 보고 저장하지 않는다
 * @param tokenKey 본인 확인 토큰 서명 키(32바이트 이상). 비우면 시작할 때마다 새로 만든다(로컬·시험). 배포는 꼭 넣는다
 * @param webBaseUrl 메일 속 링크의 화면 주소(예: https://www.matfollow.com)
 */
@Validated
@ConfigurationProperties("matfollow.inquiry")
public record InquiryProperties(
    @Min(1) @DefaultValue("60") int hourlyLimit,
    @DefaultValue("3s") Duration minimumElapsed,
    @Nullable String tokenKey,
    @DefaultValue("http://localhost:3000") String webBaseUrl) {}
