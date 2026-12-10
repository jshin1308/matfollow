package com.matfollow.operation.application;

import org.jspecify.annotations.Nullable;

/**
 * 누구나 볼 수 있는 운영 설정. 여기 있는 키와 필드만 공개된다(코드에 둔 공개 허용 목록). 키를 더할 때는 공개해도 되는지 PR에서 확인한다.
 *
 * @param maintenance 점검 모드 안내. 설정이 없으면 null
 */
public record PublicSiteSettings(@Nullable Maintenance maintenance) {

  /**
   * 점검 모드({@code site_settings.key = 'maintenance'}).
   *
   * @param enabled 점검 중인지
   * @param message 화면 띠에 보일 안내 문구
   */
  public record Maintenance(boolean enabled, @Nullable String message) {}
}
