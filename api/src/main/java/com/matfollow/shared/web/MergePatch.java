package com.matfollow.shared.web;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * JSON Merge Patch(RFC 7396) 본문 읽기(API 명세서 3.2). 빠진 필드는 그대로 두고, {@code null}은 값을 지운다. 정한 필드 밖의 이름,
 * 형식이 틀린 값, 지울 수 없는 필드의 {@code null}은 400 {@code VALIDATION_FAILED}. 글자는 유니코드 NFC로 맞춘다(FR-DATA-05).
 */
public final class MergePatch {

  /** {@code application/merge-patch+json}. */
  public static final String MEDIA_TYPE = "application/merge-patch+json";

  private final JsonNode body;

  private MergePatch(JsonNode body) {
    this.body = body;
  }

  /** 본문을 읽는다. 객체가 아니거나 모르는 필드가 있으면 400. */
  public static MergePatch of(JsonNode body, Set<String> fields) {
    if (!body.isObject()) {
      throw invalid("본문은 JSON 객체여야 합니다.");
    }
    for (String field : body.propertyNames()) {
      if (!fields.contains(field)) {
        throw invalid("고칠 수 없는 필드입니다: " + field);
      }
    }
    return new MergePatch(body);
  }

  /** 본문에 이 필드가 있는지(값이 null이어도 있음). */
  public boolean has(String field) {
    return body.has(field);
  }

  /** 지울 수 없는 글자 필드. 앞뒤 공백을 빼고 1자 이상 {@code max}자 이하. */
  public String requiredText(String field, int max) {
    String value = text(field, max);
    if (value == null) {
      throw invalid(field + "는 비울 수 없습니다.");
    }
    return value;
  }

  /** 지울 수 있는 글자 필드. {@code null}이면 지움. */
  public @Nullable String text(String field, int max) {
    JsonNode node = body.get(field);
    if (node == null || node.isNull()) {
      return null;
    }
    if (!node.isString()) {
      throw invalid(field + "는 글자여야 합니다.");
    }
    String value = Normalizer.normalize(node.asString().strip(), Normalizer.Form.NFC);
    if (value.isEmpty() || value.length() > max) {
      throw invalid(field + "는 1~" + max + "자여야 합니다.");
    }
    return value;
  }

  /** 지울 수 있는 날짜 필드({@code yyyy-MM-dd}). */
  public @Nullable LocalDate date(String field) {
    String value = text(field, 10);
    if (value == null) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException ex) {
      throw invalid(field + "는 yyyy-MM-dd 형식이어야 합니다.");
    }
  }

  /** 지울 수 없는 참·거짓 필드. */
  public boolean requiredBoolean(String field) {
    JsonNode node = body.get(field);
    if (node == null || !node.isBoolean()) {
      throw invalid(field + "는 true 또는 false여야 합니다.");
    }
    return node.asBoolean();
  }

  /** 지울 수 없는 숫자 필드. {@code min}~{@code max} 안이어야 한다. */
  public double requiredNumber(String field, double min, double max) {
    JsonNode node = body.get(field);
    if (node == null || !node.isNumber()) {
      throw invalid(field + "는 숫자여야 합니다.");
    }
    double value = node.asDouble();
    if (value < min || value > max) {
      throw invalid(field + "는 " + min + "~" + max + " 사이여야 합니다.");
    }
    return value;
  }

  /** 지울 수 있는 숫자 필드(정수). */
  public @Nullable Integer integer(String field, int min, int max) {
    JsonNode node = body.get(field);
    if (node == null || node.isNull()) {
      return null;
    }
    if (!node.isIntegralNumber() || node.asLong() < min || node.asLong() > max) {
      throw invalid(field + "는 " + min + "~" + max + " 사이의 정수여야 합니다.");
    }
    return node.asInt();
  }

  /** 지울 수 있는 내부 번호 필드(1 이상의 정수). */
  public @Nullable Long id(String field) {
    JsonNode node = body.get(field);
    if (node == null || node.isNull()) {
      return null;
    }
    if (!node.isIntegralNumber() || !node.canConvertToLong() || node.asLong() < 1) {
      throw invalid(field + "는 1 이상의 정수여야 합니다.");
    }
    return node.asLong();
  }

  private static ApiException invalid(String detail) {
    return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
  }
}
