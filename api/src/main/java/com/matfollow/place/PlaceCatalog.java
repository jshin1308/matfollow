package com.matfollow.place;

import java.util.Optional;

/** 다른 모듈(콘텐츠)이 가게를 찾을 때 쓰는 공개 형식(결정 기록 0011). */
public interface PlaceCatalog {

  /** 삭제 표시되지 않은 가게를 공개 번호로 찾는다. */
  Optional<PlaceRef> findActive(String publicId);

  /** 다른 모듈에 보이는 가게 정보. */
  record PlaceRef(long id, String publicId, String name, String address) {}
}
