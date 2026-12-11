package com.matfollow.shared.security;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 운영 권한 목록의 원본(API 명세서 10장, F-15). 이름은 Google IAM 형식 {@code 자원.동작}이다.
 *
 * <p>역할과 권한의 연결은 DB({@code app.role_permissions})에 있고, 소유자({@code owner})는 코드에서 모든 권한을 갖는다. 이름을 바꾸면
 * 저장된 연결이 끊기므로 바꾸지 않고, 없애기 전에 DB의 연결을 먼저 지운다.
 */
public enum Permission {
  DASHBOARD_READ,
  ANALYTICS_READ,
  INTAKE_READ,
  INTAKE_CREATE,
  MEDIA_READ,
  MEDIA_EDIT,
  MEDIA_PUBLISH,
  MEDIA_IMPORT,
  PERSON_READ,
  PERSON_EDIT,
  PLACE_READ,
  PLACE_EDIT,
  PLACE_DELETE,
  RESTRICTION_READ,
  RESTRICTION_APPLY,
  INQUIRY_READ,
  INQUIRY_HANDLE,
  INQUIRY_REPLY,
  PRIVACY_READ,
  PRIVACY_EXPORT,
  AUDIT_READ,
  AUDIT_EXPORT,
  MAIL_READ,
  MAIL_RETRY,
  JOB_READ,
  JOB_RUN,
  SYSTEM_READ,
  TRASH_READ,
  TRASH_RESTORE,
  SETTING_READ,
  SETTING_EDIT,
  DOCUMENT_READ,
  DOCUMENT_PUBLISH,
  TEMPLATE_READ,
  TEMPLATE_EDIT,
  ROLE_READ,
  ROLE_MANAGE,
  ADMIN_READ,
  ADMIN_MANAGE;

  /** 기본 역할: 소유자. 모든 권한을 가진다(POL-AUTH-03). */
  public static final String OWNER_ROLE = "owner";

  private final String value;

  Permission() {
    String lower = name().toLowerCase(Locale.ROOT);
    int split = lower.lastIndexOf('_');
    this.value = lower.substring(0, split) + "." + lower.substring(split + 1);
  }

  /** 저장·응답에 쓰는 이름({@code place.edit}). */
  public String value() {
    return value;
  }

  /** 저장된 이름으로 권한을 찾는다. 코드에 없는 이름이면 비어 있다. */
  public static Optional<Permission> fromValue(String value) {
    return Arrays.stream(values()).filter(p -> p.value.equals(value)).findFirst();
  }
}
