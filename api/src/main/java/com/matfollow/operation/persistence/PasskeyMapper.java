package com.matfollow.operation.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.jspecify.annotations.Nullable;

/**
 * 운영자 패스키 목록과 해제({@code auth.user_entities}, {@code auth.user_credentials}, 결정 기록 0020). 등록과 인증은
 * Spring Security의 JDBC 저장소가 한다. 패스키 사용자 이름({@code name})은 운영자 회원 id다.
 */
@Mapper
public interface PasskeyMapper {

  /**
   * 운영자의 패스키 사용자 번호를 찾고 그 행을 잠근다. 같은 운영자의 등록·해제가 동시에 돌아 "마지막 하나" 규칙을 함께 통과하지 않게 한다. 패스키 사용자가 아직 없으면
   * null.
   */
  @Nullable String lockUserEntity(@Param("name") String name);

  /** 패스키 사용자의 패스키. 등록 순서대로. */
  List<PasskeyRow> findPasskeys(@Param("userEntityId") String userEntityId);

  /** 운영자(회원 id)의 패스키. 등록 순서대로. */
  List<PasskeyRow> findPasskeysByName(@Param("name") String name);

  /** 그 패스키 사용자의 패스키 하나를 지운다. 다른 사용자의 패스키는 지우지 않는다. */
  int deletePasskey(
      @Param("userEntityId") String userEntityId, @Param("credentialId") String credentialId);

  /** 운영자(회원 id)의 패스키를 모두 지운다(패스키 초기화, POL-AUTH-06). 지운 개수. */
  int deleteAllPasskeysByName(@Param("name") String name);
}
