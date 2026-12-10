package com.matfollow.operation.application;

import com.matfollow.operation.persistence.IdentityUserRow;
import com.matfollow.operation.persistence.InvitationMapper;
import com.matfollow.operation.persistence.OperatorIdentityRow;
import com.matfollow.shared.id.PublicIds;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 소셜 계정을 운영자로 등록한다(F-15). 초대 받아들이기와 첫 소유자 명령이 함께 쓴다. 부르는 쪽의 트랜잭션 안에서 돈다.
 *
 * <ul>
 *   <li>소셜 계정이 이미 있으면 그 회원을 쓴다. 탈퇴한 회원이거나 이미 관리자로 지정돼 있으면 등록하지 않는다.
 *   <li>없으면 회원(공개 번호는 보안 난수, 화면 이름은 받은 값)과 소셜 계정 연결을 만든다.
 *   <li>관리자 지정을 지금부터 새로 넣는다.
 * </ul>
 */
@Component
public class OperatorRegistrar {

  private static final int PUBLIC_ID_ATTEMPTS = 5;

  private final InvitationMapper accounts;

  public OperatorRegistrar(InvitationMapper accounts) {
    this.accounts = accounts;
  }

  /** 등록한 운영자와 관리자 지정 번호. */
  public record Registered(OperatorIdentityRow identity, long adminId) {}

  /** 등록한다. 등록할 수 없으면 비어 있고 아무것도 쓰지 않는다. */
  public Optional<Registered> register(
      String provider, String subject, String nickname, String roleCode, @Nullable UUID grantedBy) {
    Optional<IdentityUserRow> existing = accounts.findIdentityUser(provider, subject);
    OperatorIdentityRow identity;
    if (existing.isPresent()) {
      IdentityUserRow row = existing.get();
      if (!"active".equals(row.userStatus()) || accounts.hasOpenAdmin(row.userId())) {
        return Optional.empty();
      }
      identity = new OperatorIdentityRow(row.identityId(), row.userId(), row.publicId());
    } else {
      identity = createMember(nickname, provider, subject);
    }
    long adminId = accounts.insertAdmin(identity.userId(), roleCode, grantedBy);
    return Optional.of(new Registered(identity, adminId));
  }

  private OperatorIdentityRow createMember(String nickname, String provider, String subject) {
    for (int attempt = 0; attempt < PUBLIC_ID_ATTEMPTS; attempt++) {
      String publicId = PublicIds.next();
      Optional<UUID> userId = accounts.insertUser(publicId, nickname);
      if (userId.isPresent()) {
        long identityId = accounts.insertIdentity(userId.get(), provider, subject);
        return new OperatorIdentityRow(identityId, userId.get(), publicId);
      }
    }
    throw new IllegalStateException("공개 번호를 만들지 못했습니다");
  }
}
