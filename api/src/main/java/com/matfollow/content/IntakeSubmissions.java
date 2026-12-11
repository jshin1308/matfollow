package com.matfollow.content;

import com.matfollow.shared.security.AdminActor;

/** 다른 모듈(운영)이 입력 대기열에 영상을 넣는 창구. 영상 제보 문의를 대기열로 보낼 때 쓴다. */
public interface IntakeSubmissions {

  /**
   * 영상 주소를 대기열에 넣고 항목 번호를 돌려준다. 해석할 수 없는 주소면 400 {@code UNSUPPORTED_URL}, 이미 대기 중이거나 등록된 영상이면 409.
   */
  long submitFromInquiry(AdminActor actor, String url, long inquiryId);
}
