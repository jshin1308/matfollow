package com.matfollow.operation.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.jspecify.annotations.Nullable;

/** 역할({@code app.roles})과 권한 연결({@code app.role_permissions}) 관리(F-15). */
@Mapper
public interface RoleMapper {

  /** 지우지 않은 역할. 기본 역할 먼저, 그다음 코드 순. */
  List<RoleRow> findRoles();

  /** 지우지 않은 역할 한 행을 잠그고 읽는다. */
  Optional<RoleRow> lockRole(@Param("code") String code);

  /** 역할을 넣는다. 코드가 이미 있으면(지운 역할 포함) 넣지 않고 0. */
  int insertRole(
      @Param("code") String code,
      @Param("name") String name,
      @Param("description") @Nullable String description,
      @Param("createdBy") UUID createdBy);

  /** 이름과 설명을 바꾼다. */
  int updateRole(
      @Param("code") String code,
      @Param("name") String name,
      @Param("description") @Nullable String description,
      @Param("updatedBy") UUID updatedBy);

  /** 권한 연결을 바꾼 사람을 역할 행에 적는다({@code updated_at}이 바뀌어 ETag가 바뀐다). */
  int touchRole(@Param("code") String code, @Param("updatedBy") UUID updatedBy);

  /** 역할에 연결된 권한 이름. 정렬해서 준다. */
  List<String> findPermissions(@Param("code") String code);

  /** 권한을 연결한다. */
  int insertPermissions(
      @Param("code") String code,
      @Param("permissions") Collection<String> permissions,
      @Param("createdBy") UUID createdBy);

  /** 권한 연결을 지운다. */
  int deletePermissions(
      @Param("code") String code, @Param("permissions") Collection<String> permissions);

  /** 그 역할을 쓰는 끝나지 않은 관리자 지정과 대기 중인 초대 수. */
  int countRoleUse(@Param("code") String code);

  /** 역할에 삭제 표시를 하고 권한 연결을 지운다. */
  int markDeleted(@Param("code") String code, @Param("updatedBy") UUID updatedBy);
}
