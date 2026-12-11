package com.matfollow.content.importing;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvReadFeature;

/**
 * 일괄 등록 양식(CSV UTF-8, 결정 기록 0030)을 읽는다. 첫 줄은 머리글이고 열 순서는 자유다. 모르는 열은 무시한다(운영자 메모 열 등). 파일 모양이 틀리면
 * 400이고, 값이 틀린 행은 처리할 때 행별 오류로 남긴다.
 */
public final class ImportFile {

  /** 한 번에 받는 데이터 행 수. 행마다 쿼리 몇 개라 이 정도는 몇십 초 안에 끝난다. */
  public static final int MAX_ROWS = 2000;

  private static final CsvMapper CSV =
      CsvMapper.builder().enable(CsvReadFeature.WRAP_AS_ARRAY).build();

  /** 양식 열(머리글 글자). FR-ADMIN-13의 여섯 열에 DB가 요구하는 채널·게시일을 더했다. */
  public enum Column {
    URL("영상 주소", true),
    CHANNEL("채널", true),
    PUBLISHED_ON("게시일", true),
    PLACE_NAME("상호", true),
    ADDRESS("주소", true),
    SCENE("장면 시각", false),
    MENUS("메뉴", false),
    SPONSORED("광고 표시", false);

    final String header;
    final boolean required;

    Column(String header, boolean required) {
      this.header = header;
      this.required = required;
    }
  }

  /** 데이터 한 행. {@code rowNo}는 스프레드시트 줄 번호(머리글이 1). */
  public record Row(int rowNo, Map<Column, String> values) {

    public @Nullable String get(Column column) {
      String value = values.get(column);
      return value == null || value.isBlank() ? null : value;
    }
  }

  private ImportFile() {}

  public static List<Row> read(byte[] bytes) {
    List<String[]> lines;
    try {
      lines = CSV.readerFor(String[].class).<String[]>readValues(decode(bytes)).readAll();
    } catch (JacksonException ex) {
      throw invalid("CSV 형식이 올바르지 않습니다.");
    }
    if (lines.isEmpty()) {
      throw invalid("빈 파일입니다.");
    }
    Map<Column, Integer> index = headerIndex(lines.getFirst());
    List<Row> rows = new ArrayList<>();
    for (int i = 1; i < lines.size(); i++) {
      String[] cells = lines.get(i);
      Map<Column, String> values = new EnumMap<>(Column.class);
      index.forEach((column, at) -> {
        if (at < cells.length && !cells[at].isBlank()) {
          values.put(column, nfc(cells[at]));
        }
      });
      if (!values.isEmpty()) {
        rows.add(new Row(i + 1, values));
      }
    }
    if (rows.isEmpty()) {
      throw invalid("데이터 행이 없습니다.");
    }
    if (rows.size() > MAX_ROWS) {
      throw invalid("한 번에 " + MAX_ROWS + "행까지 올릴 수 있습니다. 파일을 나눠 주세요.");
    }
    return rows;
  }

  private static Map<Column, Integer> headerIndex(String[] header) {
    Map<Column, Integer> index = new EnumMap<>(Column.class);
    for (int i = 0; i < header.length; i++) {
      String name = nfc(header[i]);
      for (Column column : Column.values()) {
        if (column.header.equals(name)) {
          index.putIfAbsent(column, i);
        }
      }
    }
    List<String> missing = new ArrayList<>();
    for (Column column : Column.values()) {
      if (column.required && !index.containsKey(column)) {
        missing.add(column.header);
      }
    }
    if (!missing.isEmpty()) {
      throw invalid("양식에 없는 열이 있습니다: " + String.join(", ", missing));
    }
    return index;
  }

  /** 엄격한 UTF-8로 읽는다. 엑셀의 "CSV(쉼표로 분리)"는 CP949라 깨지므로 "CSV UTF-8"로 저장하게 알린다. */
  private static String decode(byte[] bytes) {
    try {
      String text =
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(bytes))
              .toString();
      return text.startsWith("﻿") ? text.substring(1) : text;
    } catch (CharacterCodingException ex) {
      throw invalid("UTF-8 글자가 아닙니다. 엑셀에서 \"CSV UTF-8(쉼표로 분리)\"로 저장해 올려 주세요.");
    }
  }

  private static String nfc(String value) {
    return Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
  }

  private static ApiException invalid(String detail) {
    return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
  }
}
