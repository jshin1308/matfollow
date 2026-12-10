package com.matfollow;

import com.matfollow.support.OperatorLogins;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * API 시험의 공통 설정. 시험 DB, MockMvc, 추적, 시험 전용 컨트롤러를 함께 올린다. 모든 API 시험이 같은 설정을 써서 Spring 시험 컨텍스트(와 DB
 * 컨테이너) 하나를 함께 쓴다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTracing
@Import({TestcontainersConfiguration.class, ApiTestControllers.class, OperatorLogins.class})
public @interface ApiTest {}
