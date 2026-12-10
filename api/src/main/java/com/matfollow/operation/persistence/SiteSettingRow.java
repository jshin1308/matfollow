package com.matfollow.operation.persistence;

/**
 * {@code app.site_settings} 한 행.
 *
 * @param key 설정 키
 * @param value 설정 값(jsonb를 JSON 글자로)
 */
public record SiteSettingRow(String key, String value) {}
