package com.matfollow.operation.persistence;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 관리자 지정({@code app.admins}) 목록과 해제(F-15). */
@Mapper
public interface AdminMapper {

  /** 끝나지 않은 관리자 지정. 시작 순서대로. */
  List<AdminRow> findActiveAdmins();

  /** 관리자 지정 한 행을 잠그고 읽는다. */
  Optional<AdminRow> lockAdmin(@Param("id") long id);

  /** 공개 회원 번호로 끝나지 않은 관리자 지정을 잠그고 읽는다(관리 명령용). */
  Optional<AdminRow> lockOpenAdminByPublicId(@Param("publicId") String publicId);

  /** 소유자 역할 행을 잠근다. 두 소유자가 동시에 서로를 해제해 소유자가 0명이 되는 경합을 막으려고, 소유자 수를 세고 바꾸는 트랜잭션이 먼저 잡는다. */
  String lockOwnerRole();

  /** 지금 유효한 소유자 수(시작했고, 끝나지 않았고, 회원이 활성). */
  int countActiveOwners();

  /** 지정을 끝낸다. 아직 시작하지 않은 지정은 시작 직후로 끝낸다(기간 검사 {@code ends_at > starts_at}). */
  int endAdmin(@Param("id") long id);
}
