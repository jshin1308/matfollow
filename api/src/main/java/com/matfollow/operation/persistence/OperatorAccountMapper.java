package com.matfollow.operation.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 운영자 계정 읽기와 로그인 기록({@code users}, {@code user_identities}, {@code admins}, {@code roles}). */
@Mapper
public interface OperatorAccountMapper {

  /**
   * 소셜 계정으로 지금 로그인할 수 있는 운영자를 찾는다: 연결이 살아 있고({@code deleted_at is null}), 회원이 활성이며, 지금 유효한 관리자 지정이
   * 있다.
   */
  Optional<OperatorIdentityRow> findLoginIdentity(
      @Param("provider") String provider, @Param("subject") String subject);

  /** 회원 번호로 지금 활성인 운영자를 찾는다. 해제·탈퇴했으면 비어 있다. */
  Optional<OperatorRow> findActiveOperator(@Param("userId") UUID userId);

  /** 역할에 연결된 권한 이름. 정렬해서 준다. */
  List<String> findRolePermissions(@Param("roleCode") String roleCode);

  /** 그 소셜 계정의 마지막 로그인 시각을 지금으로. */
  int markLoggedIn(@Param("identityId") long identityId);
}
