package com.matfollow.support;

import com.matfollow.operation.command.OperatorCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 로컬 실행({@code spring-boot:test-run})과 브라우저 시험(E2E)용 처음 데이터. 활성 소유자가 없으면 가짜 공급자의 사용자 번호 {@link
 * #OWNER_SUBJECT}로 소유자를 만든다(첫 소유자 명령과 같은 길). 시험 컨테이너 DB에만 쓰인다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class LocalDevData {

  /** 가짜 공급자 로그인 화면에 넣을 소유자의 사용자 번호. */
  public static final String OWNER_SUBJECT = "local-owner";

  private static final Logger log = LoggerFactory.getLogger(LocalDevData.class);

  @Bean
  @Order(0)
  ApplicationRunner localOwner(OperatorCommands commands, JdbcTemplate jdbc) {
    return args -> {
      Integer owners =
          jdbc.queryForObject(
              "select count(*) from app.admins where role_code = 'owner' and ends_at is null",
              Integer.class);
      if (owners == null || owners == 0) {
        String publicId = commands.bootstrapOwner("kakao", OWNER_SUBJECT, "로컬 소유자");
        log.info("로컬 소유자를 만들었습니다: publicId={}, 가짜 로그인 sub={}", publicId, OWNER_SUBJECT);
      }
    };
  }
}
