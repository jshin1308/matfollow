package com.matfollow.place.application;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/**
 * 공공데이터포털 행정안전부 인허가 조회서비스(예: {@code /1741000/general_restaurants})를 부른다(설계 문서 F-05 2단계). 2026년 1월
 * 지방행정 인허가 데이터가 공공데이터포털로 옮겨 가며 열린 API로, 매일 2일 전 기준으로 갱신되고 좌표는 EPSG:5174다. 시간 제한은 Spring Boot 공통
 * 설정(연결 2초·응답 5초), 실패하면 간격을 늘려 3번 더 부른다.
 */
public class DataGoKrLicenseSource implements LicenseSource {

  static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private static final DateTimeFormatter POINT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
  private static final String OPEN_STATUS = "01";

  private final RestClient client;
  private final LicenseProperties properties;
  private final RetryTemplate retry;

  public DataGoKrLicenseSource(RestClient.Builder builder, LicenseProperties properties) {
    this.client = builder.baseUrl(properties.baseUrl()).build();
    this.properties = properties;
    this.retry =
        new RetryTemplate(
            RetryPolicy.builder()
                .includes(RestClientException.class, IllegalStateException.class)
                .maxRetries(3)
                .delay(properties.retryDelay())
                .multiplier(2)
                .build());
  }

  @Override
  public Page fetch(String serviceCode, @Nullable Instant changedSince, int pageNo) {
    String endpoint = properties.endpoints().of(serviceCode);
    if (endpoint == null) {
      throw new IllegalArgumentException("인허가 업종의 오퍼레이션 경로가 설정에 없습니다: " + serviceCode);
    }
    Map<String, Object> values = new HashMap<>();
    values.put("key", String.valueOf(properties.serviceKey()));
    values.put("page", pageNo);
    values.put("rows", properties.pageSize());
    values.put("since", changedSince == null ? "" : POINT.format(changedSince.atZone(SEOUL)));
    String template =
        "/"
            + endpoint
            + "?serviceKey={key}&pageNo={page}&numOfRows={rows}&returnType=json"
            + (changedSince == null ? "" : "&cond[DAT_UPDT_PNT::GTE]={since}");
    JsonNode root;
    try {
      root =
          retry.execute(() -> {
            JsonNode body = client.get().uri(template, values).retrieve().body(JsonNode.class);
            if (body == null) {
              throw new IllegalStateException("인허가 원본이 빈 응답을 주었습니다.");
            }
            checkHeader(body);
            return body;
          });
    } catch (RetryException e) {
      Throwable cause = e.getCause() != null ? e.getCause() : e;
      throw new IllegalStateException(
          "인허가 원본 호출 실패(" + serviceCode + " " + pageNo + "쪽): " + cause.getMessage(), cause);
    }
    return parse(serviceCode, root);
  }

  /** 공공데이터포털 응답 머리의 결과 코드. 정상은 {@code 00}(또는 {@code 0}). */
  private static void checkHeader(JsonNode root) {
    JsonNode header = root.path("response").path("header");
    if (header.isMissingNode()) {
      header = root.path("header");
    }
    String code = header.path("resultCode").asString("00");
    if (!code.equals("00") && !code.equals("0")) {
      throw new IllegalStateException(
          "인허가 원본 오류 " + code + ": " + header.path("resultMsg").asString(""));
    }
  }

  static Page parse(String serviceCode, JsonNode root) {
    JsonNode body = root.path("response").path("body");
    if (body.isMissingNode()) {
      body = root.path("body");
    }
    JsonNode items = body.path("items");
    if (items.has("item")) {
      items = items.path("item");
    }
    List<JsonNode> rows = new ArrayList<>();
    if (items.isArray()) {
      items.forEach(rows::add);
    } else if (items.isObject()) {
      rows.add(items);
    }
    List<LicenseRecord> records = new ArrayList<>();
    int skipped = 0;
    for (JsonNode row : rows) {
      LicenseRecord record = toRecord(serviceCode, row);
      if (record == null) {
        skipped++;
      } else {
        records.add(record);
      }
    }
    return new Page(records, skipped, body.path("totalCount").asLong(rows.size()));
  }

  static @Nullable LicenseRecord toRecord(String serviceCode, JsonNode row) {
    String mgmtNo = text(row, 40, "MNG_NO");
    String name = text(row, 100, "BPLC_NM");
    if (mgmtNo == null || name == null) {
      return null;
    }
    try {
      return new LicenseRecord(
          mgmtNo,
          serviceCode,
          name,
          text(row, 300, "ROAD_NM_ADDR"),
          text(row, 300, "LOTNO_ADDR"),
          text(row, 50, "BZSTAT_SE_NM"),
          OPEN_STATUS.equals(text(row, 10, "SALS_STTS_CD")),
          text(row, 20, "DTL_SALS_STTS_NM", "SALS_STTS_NM"),
          date(text(row, 20, "LCPMT_YMD")),
          date(text(row, 20, "CLSBIZ_YMD")),
          number(text(row, 30, "XCRD", "CRD_INFO_X")),
          number(text(row, 30, "YCRD", "CRD_INFO_Y")),
          point(
              text(row, 30, "DAT_UPDT_PNT", "LAST_MDFCN_PNT", "DATA_UPDT_YMD", "LAST_MDFCN_YMD")));
    } catch (RuntimeException e) {
      return null;
    }
  }

  /** 앞뒤 공백을 지우고 NFC로 맞춘 첫 번째 값. 길면 자른다(DB CHECK와 같은 길이). */
  private static @Nullable String text(JsonNode row, int max, String... fields) {
    for (String field : fields) {
      JsonNode value = row.get(field);
      if (value != null && !value.isNull()) {
        String text = Normalizer.normalize(value.asString("").strip(), Normalizer.Form.NFC);
        if (!text.isEmpty()) {
          return text.length() > max ? text.substring(0, max) : text;
        }
      }
    }
    return null;
  }

  private static String digits(String value) {
    return value.replaceAll("[^0-9]", "");
  }

  static @Nullable LocalDate date(@Nullable String value) {
    if (value == null) {
      return null;
    }
    String d = digits(value);
    return d.length() >= 8
        ? LocalDate.parse(d.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE)
        : null;
  }

  static @Nullable Instant point(@Nullable String value) {
    if (value == null) {
      return null;
    }
    String d = digits(value);
    if (d.length() >= 14) {
      return LocalDateTime.parse(d.substring(0, 14), POINT).atZone(SEOUL).toInstant();
    }
    LocalDate date = date(d);
    return date == null ? null : date.atStartOfDay(SEOUL).toInstant();
  }

  private static @Nullable Double number(@Nullable String value) {
    if (value == null) {
      return null;
    }
    double number = Double.parseDouble(value);
    return Double.isFinite(number) && number != 0 ? number : null;
  }
}
