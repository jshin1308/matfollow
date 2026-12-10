package com.matfollow;

import org.springframework.boot.SpringApplication;

/**
 * 로컬 개발용 시작점: 시험과 같은 PostGIS 컨테이너를 띄우고 API를 실행한다.
 *
 * <p>{@code ./mvnw -pl api spring-boot:test-run}
 */
public class TestMatfollowApiApplication {

  public static void main(String[] args) {
    SpringApplication.from(MatfollowApiApplication::main)
        .with(TestcontainersConfiguration.class)
        .run(args);
  }
}
