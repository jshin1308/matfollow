package com.matfollow.operation.application;

import com.matfollow.operation.persistence.EventLogMapper;
import com.matfollow.operation.persistence.EventLogMapper.EventLine;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 행동 로그 수집(설계 문서 F-18, FR-EVT-01~04). 화면이 모아 보낸 묶음을 허용 목록으로 거른 뒤 INSERT 한 번으로 넣는다. 정해지지 않은 종류·키·값은
 * 조용히 버린다(위치·이메일 같은 값이 섞여 들어오지 않게). IP·위치는 받지도 남기지도 않는다(NFR-PRIV-01).
 */
@Service
public class EventService {

  public static final int MAX_EVENTS = 20;
  private static final int MAX_TEXT = 100;
  private static final Duration MAX_AGE = Duration.ofDays(1);
  private static final Duration MAX_SKEW = Duration.ofMinutes(5);
  private static final Pattern LONG_DIGITS = Pattern.compile("[0-9]{7,}");
  private static final Pattern PLACE_ID = Pattern.compile("^[0-9a-z]{10}$");

  /** 종류별로 받는 {@code props} 키(F-18 "이벤트 종류"). */
  static final Map<String, Set<String>> ALLOWED =
      Map.ofEntries(
          Map.entry("page_view", Set.of("page")),
          Map.entry("place_view", Set.of()),
          Map.entry("video_play", Set.of("mediaId")),
          Map.entry("directions_click", Set.of("app")),
          Map.entry("booking_click", Set.of("kind")),
          Map.entry("share_click", Set.of("method")),
          Map.entry("search", Set.of("query", "resultCount")),
          Map.entry("search_zero", Set.of("query")),
          Map.entry("find_lookup", Set.of("result")),
          Map.entry("save_place", Set.of("saved")),
          Map.entry("web_vitals", Set.of("name", "value", "rating")));

  static final Set<String> ENTRIES = Set.of("search", "video_link", "map", "share", "direct");
  static final Set<String> DEVICES = Set.of("mobile", "tablet", "desktop");

  private final EventLogMapper events;
  private final JsonMapper json;

  public EventService(EventLogMapper events, JsonMapper json) {
    this.events = events;
    this.json = json;
  }

  /** 받은 묶음을 넣는다. 넣은 줄 수를 돌려준다. 묶음이 20건을 넘으면 400. */
  @Transactional
  public int record(JsonNode batch) {
    JsonNode list = batch.path("events");
    if (!list.isArray()) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "events 목록이 필요합니다.");
    }
    if (list.size() > MAX_EVENTS) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "한 번에 20건까지 보낼 수 있습니다.");
    }
    Instant now = Instant.now();
    List<EventLine> lines = new ArrayList<>();
    for (JsonNode event : list) {
      EventLine line = line(event, now);
      if (line != null) {
        lines.add(line);
      }
    }
    if (lines.isEmpty()) {
      return 0;
    }
    return events.insertAll(anonId(batch.path("anonId")), device(batch.path("device")), lines);
  }

  private @Nullable EventLine line(JsonNode event, Instant now) {
    String type = event.path("type").asString("");
    Set<String> keys = ALLOWED.get(type);
    Instant occurredAt = instant(event.path("occurredAt"));
    if (keys == null || occurredAt == null) {
      return null;
    }
    if (occurredAt.isBefore(now.minus(MAX_AGE)) || occurredAt.isAfter(now.plus(MAX_SKEW))) {
      return null;
    }
    String place = event.path("placeId").asString("");
    String entry = event.path("entry").asString("");
    Map<String, Object> props = new LinkedHashMap<>();
    JsonNode given = event.path("props");
    for (String key : keys) {
      Object value = scalar(given.path(key));
      if (value != null) {
        props.put(key, key.equals("query") ? mask((String) value) : value);
      }
    }
    return new EventLine(
        type,
        occurredAt,
        PLACE_ID.matcher(place).matches() ? place : null,
        ENTRIES.contains(entry) ? entry : null,
        props.isEmpty() ? null : json.writeValueAsString(props));
  }

  /** 글자(100자까지)·숫자·참거짓만 받는다. 객체·배열은 버린다. */
  private static @Nullable Object scalar(JsonNode node) {
    if (node.isString()) {
      String text = node.asString().strip();
      return text.isEmpty() ? null : text.substring(0, Math.min(text.length(), MAX_TEXT));
    }
    if (node.isNumber()) {
      return node.numberValue();
    }
    if (node.isBoolean()) {
      return node.asBoolean();
    }
    return null;
  }

  /** 검색어에 섞인 전화번호·주문번호 같은 긴 숫자를 가린다(F-18). */
  static String mask(String query) {
    return LONG_DIGITS.matcher(query).replaceAll(match -> "*".repeat(match.group().length()));
  }

  private static @Nullable Instant instant(JsonNode node) {
    try {
      return node.isString() ? Instant.parse(node.asString()) : null;
    } catch (RuntimeException ex) {
      return null;
    }
  }

  private static @Nullable UUID anonId(JsonNode node) {
    try {
      return node.isString() ? UUID.fromString(node.asString()) : null;
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private static @Nullable String device(JsonNode node) {
    String value = node.asString("");
    return DEVICES.contains(value) ? value : null;
  }
}
