package com.matfollow.place.application;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 인허가 동기화 설정({@code matfollow.license}, 설계 문서 F-05, 결정 기록 0035).
 *
 * @param serviceKey 공공데이터포털 인증키(Decoding 키). 비우면 매일 동기화를 건너뛴다(로컬·시험)
 * @param baseUrl 행정안전부 인허가 조회서비스 주소
 * @param endpoints 업종(service_code)별 오퍼레이션 경로. 공공데이터포털 활용신청 화면의 명세와 맞춘다
 * @param pageSize 한 번에 받는 행 수(공공데이터포털 최대 100)
 * @param overlap 지난 성공 실행보다 이만큼 앞부터 다시 받는다(원본이 2일 전 기준으로 갱신됨). 같은 행은 갱신 시점이 같으면 건너뛴다
 * @param retryDelay 실패한 호출을 다시 하기 전 첫 대기(이후 두 배씩, 3번까지)
 */
@Validated
@ConfigurationProperties("matfollow.license")
public record LicenseProperties(
    @Nullable String serviceKey,
    @DefaultValue("https://apis.data.go.kr/1741000") String baseUrl,
    @DefaultValue Endpoints endpoints,
    @Min(1) @Max(100) @DefaultValue("100") int pageSize,
    @DefaultValue("3d") Duration overlap,
    @DefaultValue("2s") Duration retryDelay) {

  /**
   * 업종별 오퍼레이션 경로. 환경 변수(예: {@code MATFOLLOW_LICENSE_ENDPOINTS_RESTRESTAURANT})로 바꿀 수 있게 맵이 아니라 이름
   * 있는 값으로 둔다(환경 변수로 맵 키에 밑줄을 넣을 수 없음).
   */
  public record Endpoints(
      @DefaultValue("general_restaurants") String generalRestaurant,
      @DefaultValue("rest_restaurants") String restRestaurant,
      @DefaultValue("bakeries") String bakery) {

    /** 업종 코드(service_code)의 경로. 모르는 업종이면 null. */
    public @Nullable String of(String serviceCode) {
      return switch (serviceCode) {
        case "general_restaurant" -> generalRestaurant;
        case "rest_restaurant" -> restRestaurant;
        case "bakery" -> bakery;
        default -> null;
      };
    }
  }

  public boolean enabled() {
    return serviceKey != null && !serviceKey.isBlank();
  }
}
