package com.matfollow.operation.web;

import com.matfollow.operation.application.AdminService.Actor;
import com.matfollow.operation.application.InvitationService;
import com.matfollow.operation.application.InvitationService.CreatedInvitation;
import com.matfollow.operation.application.InvitationService.InvitationView;
import com.matfollow.operation.application.OperatorProfile;
import com.matfollow.operation.security.CurrentOperator;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.ClientIpResolver;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 운영자 초대(API 명세서 9.7·8.1, F-15, 결정 기록 0022). */
@RestController
class InvitationsController {

  private final InvitationService invitations;
  private final ClientIpResolver clientIps;

  InvitationsController(InvitationService invitations, ClientIpResolver clientIps) {
    this.invitations = invitations;
    this.clientIps = clientIps;
  }

  /** 초대 만들기 요청. */
  record InvitationRequest(
      @Schema(description = "초대할 역할 코드", example = "operator")
          @NotBlank
          @Pattern(regexp = "^[a-z_]{1,30}$")
          String roleCode,
      @Schema(description = "등록될 운영자의 화면 이름", example = "김운영") @NotBlank @Size(min = 1, max = 30)
          String nickname) {}

  /** 역할. */
  record InvitationRole(String code, String name) {}

  /**
   * 초대. {@code status}는 {@code pending}·{@code accepted}·{@code revoked}·{@code expired}. {@code
   * etag}는 취소할 때 {@code If-Match}로 보낸다.
   */
  record Invitation(
      String id,
      InvitationRole role,
      String nickname,
      String createdBy,
      String status,
      Instant createdAt,
      Instant expiresAt,
      @Nullable Instant acceptedAt,
      @Nullable String acceptedPublicId,
      @Nullable Instant revokedAt,
      String etag) {}

  /** 만든 초대. {@code token}은 이 응답에서 한 번만 준다. 화면이 초대 링크({@code /admin/invite#토큰})로 만들어 전한다. */
  record CreatedInvitationResponse(
      String id,
      InvitationRole role,
      String nickname,
      String status,
      Instant createdAt,
      Instant expiresAt,
      @Schema(description = "초대 토큰(256비트, base64url 43자). 다시 받을 수 없다") String token,
      String etag) {}

  /** 초대 목록. 몇 건뿐이라 한 쪽에 모두 준다. */
  record InvitationList(List<Invitation> items, String nextPageToken, int totalSize) {}

  /** 초대 확인 요청. */
  record InvitationClaim(
      @Schema(description = "초대 링크의 토큰") @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{43}$")
          String token) {}

  /** 운영자 초대를 만든다. 7일 동안 한 번 쓸 수 있다. 없는 역할이면 422. */
  @PostMapping(path = "/admin/invitations", version = ApiVersions.V1)
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permission.ADMIN_MANAGE)
  ResponseEntity<CreatedInvitationResponse> createInvitation(
      @Valid @RequestBody InvitationRequest body, HttpServletRequest request) {
    OperatorProfile operator = CurrentOperator.require(request);
    CreatedInvitation created =
        invitations.create(
            new Actor(operator.userId(), operator.publicId()),
            body.roleCode(),
            body.nickname(),
            CurrentOperator.clientIp(request, clientIps));
    InvitationView view = created.invitation();
    return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + view.id()))
        .cacheControl(CacheControl.noStore())
        .eTag(view.etag())
        .body(
            new CreatedInvitationResponse(
                Long.toString(view.id()),
                new InvitationRole(view.roleCode(), view.roleName()),
                view.nickname(),
                view.status(),
                view.createdAt(),
                view.expiresAt(),
                created.token(),
                view.etag()));
  }

  /** 초대 목록. 최근 것부터. 토큰은 주지 않는다. */
  @GetMapping(path = "/admin/invitations", version = ApiVersions.V1)
  @RequiresPermission(Permission.ADMIN_READ)
  ResponseEntity<InvitationList> listInvitations() {
    List<Invitation> items =
        invitations.list().stream().map(InvitationsController::invitation).toList();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new InvitationList(items, "", items.size()));
  }

  /** 대기 중인 초대를 취소한다. 이미 쓰였거나 취소됐으면 409. */
  @PostMapping(path = "/admin/invitations/{id}:revoke", version = ApiVersions.V1)
  @RequiresPermission(Permission.ADMIN_MANAGE)
  ResponseEntity<Invitation> revokeInvitation(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "목록에서 받은 etag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      HttpServletRequest request) {
    OperatorProfile operator = CurrentOperator.require(request);
    InvitationView revoked =
        invitations.revoke(
            new Actor(operator.userId(), operator.publicId()),
            id,
            ifMatch,
            CurrentOperator.clientIp(request, clientIps));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .eTag(revoked.etag())
        .body(invitation(revoked));
  }

  /**
   * 초대 링크 확인(로그인 없는 쓰기, 화면 출처에서만). 맞으면 세션에 초대를 담고 204. 화면은 이어서 소셜 로그인으로 보낸다. 쓸 수 없는 초대면 400 {@code
   * INVITATION_INVALID}.
   */
  @PostMapping(path = "/admin-invitations:claim", version = ApiVersions.V1)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  ResponseEntity<Void> claimInvitation(
      @Valid @RequestBody InvitationClaim body, HttpServletRequest request) {
    long id = invitations.claim(body.token());
    HttpSession session = request.getSession();
    session.setAttribute(InvitationService.SESSION_ATTRIBUTE, id);
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  private static Invitation invitation(InvitationView view) {
    return new Invitation(
        Long.toString(view.id()),
        new InvitationRole(view.roleCode(), view.roleName()),
        view.nickname(),
        view.createdByPublicId(),
        view.status(),
        view.createdAt(),
        view.expiresAt(),
        view.acceptedAt(),
        view.acceptedPublicId(),
        view.revokedAt(),
        view.etag());
  }
}
