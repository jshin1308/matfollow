# syntax=docker/dockerfile:1
# API 이미지(결정 기록 0025). 저장소 루트에서 빌드한다: docker build -f api/Dockerfile .
# 구조는 Spring Boot 공식 문서 "Dockerfiles"의 계층 추출 방식을 따른다:
# https://docs.spring.io/spring-boot/reference/packaging/container-images/dockerfiles.html

# 1) jar 빌드. 형식 검사와 시험은 CI의 api 작업(./mvnw verify)이 이미 하므로 여기서는 건너뛴다.
FROM eclipse-temurin:25-jdk-noble@sha256:e1a6ad3d4280bd8c0e501c240b51c85534caf2322a2ae9156fc64ed263f3892f AS build
# Maven Wrapper는 unzip이 없으면 .tar.gz를 받아 .zip용 체크섬 확인에 실패한다. 기반 이미지에 unzip이 없어 더한다.
RUN apt-get update \
 && apt-get install -y --no-install-recommends unzip \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn/wrapper/maven-wrapper.properties .mvn/wrapper/
COPY api/pom.xml api/
COPY api/src/main api/src/main
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -ntp -pl api -am package -Dmaven.test.skip=true -Dspotless.check.skip=true \
 && cp api/target/matfollow-api-*.jar application.jar

# 2) 의존성·로더·앱을 계층으로 나눠 푼다. 앱 코드만 바뀐 배포는 마지막 계층만 다시 받는다.
RUN java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# 3) 실행 이미지: JRE만 담고 root가 아닌 사용자로 돈다.
FROM eclipse-temurin:25-jre-noble@sha256:22979b66470fe2b26bfe2716793388ddcc131cc6965772f1d0383c8154138fdd
# root가 아닌지 이미지 밖에서 확인할 수 있게 숫자 UID로 둔다.
RUN groupadd --system --gid 10001 matfollow \
 && useradd --system --uid 10001 --gid matfollow --no-create-home matfollow
WORKDIR /application
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
# 4) AOT 캐시(Java 25): 연습 실행으로 앱 문맥을 한 번 띄워 app.aot를 만들고, 실행 때 -XX:AOTCache로 시작을 줄인다.
# https://docs.spring.io/spring-boot/reference/packaging/aot-cache.html
# 연습 실행은 DB에 붙지 않는다(문맥이 뜨면 바로 끝남). 필수 설정만 이 단계에 자리 값으로 넣고 이미지에는 남기지 않는다.
RUN SPRING_PROFILES_ACTIVE=prod \
    SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:1/aot-training \
    SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTID=aot-training \
    SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTSECRET=aot-training \
    SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTID=aot-training \
    SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTSECRET=aot-training \
    MATFOLLOW_INQUIRY_TOKEN_KEY=aot-training-aot-training-aot-training \
    java -XX:AOTCacheOutput=app.aot -Dspring.context.exit=onRefresh -jar application.jar > /dev/null
USER 10001:10001
EXPOSE 8081
# 프로필(SPRING_PROFILES_ACTIVE)과 접속 정보는 실행 환경이 넣는다(배포 가이드 5.1).
# 컨테이너 메모리 한도의 75%를 힙으로 쓴다(JVM 기본은 25%).
ENTRYPOINT ["java", "-XX:AOTCache=app.aot", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
