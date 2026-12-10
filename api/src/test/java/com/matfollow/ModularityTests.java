package com.matfollow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import modularityfixture.FixtureRoot;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

/** 모듈 경계 시험(결정 기록 0011). 모듈 사이에는 공개 패키지만 쓸 수 있고 순환 의존이 없어야 한다. */
class ModularityTests {

  static final ApplicationModules MODULES = ApplicationModules.of(MatfollowApiApplication.class);

  @Test
  void modulesRespectBoundaries() {
    MODULES.verify();
  }

  @Test
  void appHasTheFourPlannedModules() {
    assertThat(MODULES.stream().map(ApplicationModule::getIdentifier).map(Object::toString))
        .containsExactlyInAnyOrder("shared", "place", "content", "operation");
  }

  /** 검사가 실제로 위반을 잡는지 시험 전용 견본(다른 모듈의 internal 패키지 사용)으로 확인한다. */
  @Test
  void verifyRejectsAccessToAnotherModulesInternals() {
    var fixture = ApplicationModules.of(FixtureRoot.class, location -> true);

    assertThatExceptionOfType(Violations.class)
        .isThrownBy(fixture::verify)
        .withMessageContaining("BetaSecret");
  }
}
