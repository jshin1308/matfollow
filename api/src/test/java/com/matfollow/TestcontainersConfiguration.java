package com.matfollow;

import com.matfollow.support.FakeOidcProviderConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 운영(RDS for PostgreSQL)과 같은 PostgreSQL 18 + PostGIS 3.6 이미지로 시험 DB를 띄운다. 앱이 로그인 설정 없이는 시작하지 않으므로
 * 가짜 OIDC 공급자도 함께 올린다.
 */
@TestConfiguration(proxyBeanMethods = false)
@Import(FakeOidcProviderConfiguration.class)
public class TestcontainersConfiguration {

  static final DockerImageName POSTGIS_IMAGE =
      DockerImageName.parse("postgis/postgis:18-3.6").asCompatibleSubstituteFor("postgres");

  /** API 실행 역할. 역할은 infra/local/initdb/01-roles.sql이 만든다. */
  public static final String APP_ROLE = "matfollow_app";

  public static final String APP_ROLE_PASSWORD = "matfollow_app";

  /** 시험 DB. Spring 시험 컨텍스트 캐시 덕분에 같은 설정의 시험은 컨테이너 하나를 함께 쓴다. 컨테이너의 기본 사용자가 마이그레이션 역할(표 소유자)이다. */
  @Bean
  @ServiceConnection
  PostgreSQLContainer postgresContainer() {
    return new PostgreSQLContainer(POSTGIS_IMAGE).withInitScript("db/initdb/01-roles.sql");
  }
}
