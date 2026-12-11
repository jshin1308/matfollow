package com.matfollow.shared.openapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * 웹 계층의 요청·응답 레코드 이름이 겹치지 않는지 본다.
 *
 * <p>springdoc은 스키마 이름을 클래스의 짧은 이름으로 정하므로, 두 컨트롤러가 같은 이름의 레코드를 쓰면 한쪽 스키마가 다른 쪽을 덮어 API 계약과 웹 타입이
 * 틀어진다(예: 공개 {@code Media}가 관리자 {@code Media}로 적힘). 이름을 겹치지 않게 지으면 막을 수 있다.
 */
class SchemaNameUniquenessTests {

  @Test
  void webRecordsHaveUniqueSimpleNames() throws IOException, ClassNotFoundException {
    var resolver = new PathMatchingResourcePatternResolver();
    Map<String, List<String>> byName = new TreeMap<>();
    for (Resource resource : resolver.getResources("classpath*:com/matfollow/*/web/*.class")) {
      String path = resource.getURL().getPath();
      String binaryName =
          path.substring(path.indexOf("com/matfollow/"), path.length() - ".class".length())
              .replace('/', '.');
      Class<?> type = Class.forName(binaryName, false, getClass().getClassLoader());
      if (type.isRecord()) {
        byName.computeIfAbsent(type.getSimpleName(), k -> new ArrayList<>()).add(binaryName);
      }
    }
    assertThat(byName).as("웹 계층 레코드").isNotEmpty();
    var duplicates = byName.values().stream().filter(names -> names.size() > 1).toList();
    assertThat(duplicates).as("이름이 겹치는 레코드").isEmpty();
  }
}
