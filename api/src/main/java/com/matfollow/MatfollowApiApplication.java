package com.matfollow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MatfollowApiApplication {

  public static void main(String[] args) {
    ConfigurableApplicationContext context =
        SpringApplication.run(MatfollowApiApplication.class, args);
    // 일회용 관리 명령(결정 기록 0023)이면 실행을 마친 뒤 끝낸다. 웹 서버로 뜬 API는 그대로 둔다.
    if (context.getEnvironment().containsProperty("matfollow.command.name")) {
      System.exit(SpringApplication.exit(context));
    }
  }
}
