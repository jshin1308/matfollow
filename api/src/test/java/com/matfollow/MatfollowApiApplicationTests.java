package com.matfollow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MatfollowApiApplicationTests {

  @Autowired DatabaseProbeMapper databaseProbeMapper;

  @Test
  void contextLoads() {
    // 빈 앱이 시험 DB와 함께 뜨는지 확인한다.
  }

  @Test
  void myBatisReachesPostgresql18() {
    assertThat(databaseProbeMapper.serverVersionNum()).isBetween(180000, 189999);
  }

  @Test
  void postgis36IsAvailable() {
    assertThat(databaseProbeMapper.availablePostgisVersion()).startsWith("3.6.");
  }
}
