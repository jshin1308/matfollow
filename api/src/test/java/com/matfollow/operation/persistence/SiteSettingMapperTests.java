package com.matfollow.operation.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class SiteSettingMapperTests {

  @Autowired SiteSettingMapper mapper;
  @Autowired JdbcTemplate jdbc;

  @Test
  void findsOnlyTheRequestedKeysAsJsonText() {
    jdbc.update(
        "update app.site_settings set value = '{\"enabled\": true}' where key = 'maintenance'");
    jdbc.update("insert into app.site_settings (key, value) values ('secret_key', '\"x\"')");

    var rows = mapper.findByKeys(List.of("maintenance", "missing"));

    assertThat(rows).extracting(SiteSettingRow::key).containsExactly("maintenance");
    assertThat(rows.getFirst().value()).isEqualTo("{\"enabled\": true}");
  }

  @Test
  void emptyKeyListFindsNothing() {
    assertThat(mapper.findByKeys(List.of())).isEmpty();
  }
}
