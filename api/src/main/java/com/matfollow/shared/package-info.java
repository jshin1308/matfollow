/** 공통 모듈: 설정, 로그, 오류 형식처럼 모든 모듈이 함께 쓰는 기반. 다른 모듈이 하위 패키지까지 쓸 수 있게 열어 둔다(결정 기록 0011). */
@ApplicationModule(displayName = "공통", type = ApplicationModule.Type.OPEN)
package com.matfollow.shared;

import org.springframework.modulith.ApplicationModule;
