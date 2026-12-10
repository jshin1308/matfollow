package com.matfollow.operation.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.jspecify.annotations.Nullable;

/**
 * 운영자 초대({@code app.admin_invitations})와 초대로 하는 운영자 등록({@code users}, {@code user_identities},
 * {@code admins}).
 */
@Mapper
public interface InvitationMapper {

  /** 초대를 넣고 번호를 돌려준다. 만료는 지금부터 {@code validDays}일. */
  long insertInvitation(
      @Param("tokenHash") byte[] tokenHash,
      @Param("roleCode") String roleCode,
      @Param("nickname") String nickname,
      @Param("createdBy") UUID createdBy,
      @Param("validDays") int validDays);

  /** 초대 목록. 최근 것부터. */
  List<InvitationRow> findInvitations();

  /** 초대 한 행을 잠그고 읽는다. */
  Optional<InvitationRow> lockInvitation(@Param("id") long id);

  /** 토큰 해시로 지금 쓸 수 있는(대기 중이고 만료 전) 초대를 찾는다. */
  Optional<Long> findClaimableId(@Param("tokenHash") byte[] tokenHash);

  /** 대기 중인 초대를 취소한다. */
  int revokeInvitation(@Param("id") long id, @Param("revokedBy") UUID revokedBy);

  /** 대기 중인 초대를 받아들인 것으로 표시한다. */
  int acceptInvitation(@Param("id") long id, @Param("userId") UUID userId);

  /** 지우지 않은 역할이면 공유 잠금을 걸고 코드를 돌려준다. 받아들이는 사이에 역할이 지워지지 않게 한다. */
  @Nullable String lockLiveRoleForShare(@Param("code") String code);

  /** 살아 있는 소셜 계정 연결과 그 회원. */
  Optional<IdentityUserRow> findIdentityUser(
      @Param("provider") String provider, @Param("subject") String subject);

  /** 회원을 넣는다. 공개 번호가 겹치면 넣지 않고 비어 있다. */
  Optional<UUID> insertUser(@Param("publicId") String publicId, @Param("nickname") String nickname);

  /** 소셜 계정 연결을 넣고 번호를 돌려준다. */
  long insertIdentity(
      @Param("userId") UUID userId,
      @Param("provider") String provider,
      @Param("subject") String subject);

  /** 끝나지 않은 관리자 지정이 있는지. */
  boolean hasOpenAdmin(@Param("userId") UUID userId);

  /** 관리자 지정을 넣고(지금부터) 번호를 돌려준다. */
  long insertAdmin(
      @Param("userId") UUID userId,
      @Param("roleCode") String roleCode,
      @Param("grantedBy") @Nullable UUID grantedBy);
}
