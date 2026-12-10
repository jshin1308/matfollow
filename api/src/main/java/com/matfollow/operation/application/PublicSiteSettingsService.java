package com.matfollow.operation.application;

import com.matfollow.operation.application.PublicSiteSettings.Maintenance;
import com.matfollow.operation.persistence.SiteSettingMapper;
import com.matfollow.operation.persistence.SiteSettingRow;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** 공개 운영 설정을 읽는다. DB의 값은 공개 형식(record)의 필드로만 옮겨 담아, DB에 다른 필드가 있어도 밖으로 나가지 않게 한다. */
@Service
public class PublicSiteSettingsService {

  private static final Logger log = LoggerFactory.getLogger(PublicSiteSettingsService.class);

  static final String MAINTENANCE = "maintenance";

  /** 공개 허용 키. 여기 없는 키는 읽지도 않는다. */
  static final List<String> PUBLIC_KEYS = List.of(MAINTENANCE);

  private final SiteSettingMapper mapper;
  private final JsonMapper jsonMapper;

  public PublicSiteSettingsService(SiteSettingMapper mapper, JsonMapper jsonMapper) {
    this.mapper = mapper;
    this.jsonMapper = jsonMapper;
  }

  @Transactional(readOnly = true)
  public PublicSiteSettings read() {
    Map<String, String> values =
        mapper.findByKeys(PUBLIC_KEYS).stream()
            .collect(Collectors.toMap(SiteSettingRow::key, SiteSettingRow::value));
    return new PublicSiteSettings(parse(MAINTENANCE, values.get(MAINTENANCE), Maintenance.class));
  }

  /** 값이 없거나 형식이 맞지 않으면 null. 형식이 틀린 값은 운영자가 고치도록 로그를 남긴다. */
  private <T> @Nullable T parse(String key, @Nullable String json, Class<T> type) {
    if (json == null) {
      return null;
    }
    try {
      return jsonMapper.readValue(json, type);
    } catch (JacksonException ex) {
      log.error("운영 설정 '{}'의 값 형식이 올바르지 않아 공개하지 않습니다: {}", key, ex.getOriginalMessage());
      return null;
    }
  }
}
