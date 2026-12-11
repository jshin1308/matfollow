package com.matfollow;

import com.matfollow.support.LocalDevData;
import com.matfollow.support.LocalSampleContent;
import org.springframework.boot.SpringApplication;

/**
 * 로컬 개발용 시작점: 시험과 같은 PostGIS 컨테이너와 가짜 OIDC 공급자를 띄우고 API를 실행한다. 소유자가 없으면 {@link
 * LocalDevData#OWNER_SUBJECT}로 만들고, 가게가 없으면 보기 콘텐츠({@link LocalSampleContent})를 공개한다.
 *
 * <p>{@code ./mvnw -pl api spring-boot:test-run}
 */
public class TestMatfollowApiApplication {

  public static void main(String[] args) {
    SpringApplication.from(MatfollowApiApplication::main)
        .with(TestcontainersConfiguration.class, LocalDevData.class, LocalSampleContent.class)
        .run(args);
  }
}
