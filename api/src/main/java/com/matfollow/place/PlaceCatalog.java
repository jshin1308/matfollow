package com.matfollow.place;

import com.matfollow.shared.security.AdminActor;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** 다른 모듈(콘텐츠)이 가게를 찾을 때 쓰는 공개 형식(결정 기록 0011). */
public interface PlaceCatalog {

  /** 삭제 표시되지 않은 가게를 공개 번호로 찾는다. */
  Optional<PlaceRef> findActive(String publicId);

  /**
   * 일괄 등록 행의 상호·주소로 가게를 찾는다(FR-ADMIN-13). 우리 가게에 없고 영업 중인 인허가 식당이 한 곳만 맞으면 그 인허가로 가게를 등록한다. 못 찾거나
   * 여러 곳이 맞으면 {@code problem}에 이유를 담는다.
   */
  ImportMatch matchForImport(AdminActor actor, String name, String address);

  /** 일괄 등록의 가게 찾기 결과. {@code place}와 {@code problem} 중 하나만 있다. */
  record ImportMatch(@Nullable PlaceRef place, @Nullable String problem) {}

  /** 다른 모듈에 보이는 가게 정보. */
  record PlaceRef(long id, String publicId, String name, String address, boolean located) {}
}
