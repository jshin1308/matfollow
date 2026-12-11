# 운영자 로그인 문제

| 항목 | 내용 |
| --- | --- |
| 상태 | [구축됨: API] / [계획 M6: 운영 콘솔 등록, 로그 검색 이름](M4 PR A·B·C, [결정 0019](../decisions/0019-operator-login-and-session.md)·[0020](../decisions/0020-passkey-second-factor.md)·[0022](../decisions/0022-operator-invitation-links.md)) |
| 언제 쓰나 | 운영자가 관리자 화면에 로그인하지 못할 때, 한 사람의 로그인 세션을 바로 끊어야 할 때(기기 분실, 계정 탈취 의심) |
| 알아차리는 신호 | 로그인 화면 주소의 `?error=not_registered`·`?error=invitation_invalid`·`?error=login_failed`, 초대 확인의 `INVITATION_INVALID`, 패스키 단계의 `PASSKEY_REJECTED`·`PASSKEY_INVALID`·`MFA_REQUIRED`, 운영자 문의, API 로그의 `운영자 로그인 실패`·`클라이언트 IP를 읽지 못해`·`패스키 등록 거부` |
| 영향 | 관리자 화면을 쓰지 못한다. 공개 화면(지도·가게)은 영향이 없다 |
| 필요한 권한 | 로그 보기(CloudWatch Logs), 세션을 끊을 때는 마이그레이션 역할(DB) |
| 예상 시간 | 15분 |
| 더 올릴 곳(에스컬레이션) | 패스키를 모두 잃었으면 패스키 분실 복구(POL-AUTH-06, 운영 매뉴얼 10.4)를 따른다. 모든 소유자가 로그인하지 못하면 서버에서 관리 명령 `reset-passkeys`로 복구한다(운영 매뉴얼 10.4)([0023](../decisions/0023-operator-admin-commands-and-passkey-reset.md)) |

## 증상별 원인 찾기

| 증상 | 뜻 | 할 일 |
| --- | --- | --- |
| `?error=not_registered` | 소셜 로그인은 됐지만 등록된 운영자가 아니다: 연결된 소셜 계정이 없거나 끊김(`user_identities.deleted_at`), 회원 탈퇴, 관리자 지정이 없거나 끝남(`admins.ends_at`) | 아래 1번 SQL로 확인한다. 등록·재지정은 소유자가 관리자 화면의 초대 링크로 한다(운영 매뉴얼 10.4) |
| 초대 링크가 `400 INVITATION_INVALID` 또는 로그인 뒤 `?error=invitation_invalid` | 초대가 이미 쓰였거나, 취소됐거나, 7일이 지났거나, 링크가 잘렸다. 어느 쪽인지 화면은 알려 주지 않는다 | 5번 SQL로 초대 상태를 본다. 소유자가 새 초대를 만들어 다시 보낸다 |
| 초대 확인이 `403 CSRF_INVALID` | 화면 출처(`MATFOLLOW_WEB_ORIGINS`)가 아닌 주소에서 열었다(`www`가 아닌 주소로 들어옴 등) | 배포 가이드 5.1의 `MATFOLLOW_WEB_ORIGINS`를 확인한다 |
| `?error=login_failed` | 공급자와 주고받는 단계가 실패했다: 콜백 주소·클라이언트 번호·비밀이 틀림, `state`가 안 맞음(로그인 창을 오래 열어 둠, 쿠키 차단), ID 토큰 검증 실패, 클라이언트 IP를 읽지 못함 | 2번 로그 확인 |
| 로그인 직후 다시 로그인 화면 | 세션 쿠키 `__session`이 저장되지 않았다: `http://127.0.0.1`처럼 보안 출처가 아닌 주소로 열었거나, 브라우저가 쿠키를 막음 | `https://www.matfollow.com`(로컬은 `http://localhost`)으로 다시 연다 |
| 30분 쉬었다 돌아오면 로그인 화면 | 정상. 30분 유휴·12시간 절대 만료(POL-AUTH-02) | 다시 로그인한다 |
| 운영 API가 `403 PERMISSION_DENIED` | 그 역할에 이 기능의 권한이 없다. 권한은 요청마다 DB(`role_permissions`)에서 읽는다 | 소유자가 역할의 권한을 확인한다(API 명세서 10장). 소유자는 모든 권한을 가진다 |
| 운영 API가 `403 MFA_REQUIRED` | 소셜 로그인(1단계)만 하고 패스키 인증(2단계)을 하지 않았다. 패스키가 있는데 새 패스키를 등록하려 해도 같다 | 관리자 화면에서 패스키로 인증한다 |
| 패스키 인증이 `401 PASSKEY_REJECTED` | 서명이 맞지 않거나, 다른 주소(출처)에서 열었거나, 다른 운영자의 패스키를 골랐거나, 관리자 지정이 끝났다 | `https://www.matfollow.com`에서 다시 시도하고, 본인 패스키인지 4번 SQL로 확인한다. 1단계 세션은 남아 있어 소셜 로그인을 다시 할 필요는 없다 |
| 패스키 등록이 `400 PASSKEY_INVALID` | 등록 옵션을 받은 뒤 세션이 바뀌었거나(다시 로그인, 다른 탭), 다른 주소에서 열었거나, 이미 등록한 패스키다. API 로그의 `패스키 등록 거부:` 뒤에 webauthn4j의 이유가 나온다 | 등록을 처음부터 다시 한다 |
| `?error=too_many_attempts` | 패스키 확인 화면에서 5번 실패해 화면이 로그아웃했다(ADM-00). 다른 기기의 패스키를 골랐거나 이 기기의 패스키를 지웠을 수 있다 | 처음부터 다시 로그인한다. 계속 실패하면 아래 "패스키를 모두 잃음"을 따른다 |
| 로그인 요청이 `429 RATE_LIMITED`, "요청이 너무 많아요" | 같은 IP에서 1분에 로그인 요청이 20번을 넘었다(소셜 로그인 시작·콜백, 패스키 옵션·인증, 초대 확인을 함께 셈). 사무실처럼 여러 사람이 한 IP를 쓰거나 누가 반복해서 시도하고 있다 | `Retry-After`초(최대 1분) 뒤 다시 한다. API 로그의 `로그인 요청 제한:`이 계속 보이면 공격을 의심하고 앞단(CloudFront·WAF)에서 막는다. 한도는 `MATFOLLOW_LOGIN_RATELIMIT_*`로 바꾼다(배포 가이드 5.1, [0028](../decisions/0028-login-rate-limit.md)) |
| `?error=expired` | 로그인 단계 중에 세션이 끝났다(30분 유휴 등) | 처음부터 다시 로그인한다 |
| "패스키를 지원하는 브라우저에서 열어 주세요" | 브라우저에 WebAuthn Level 3 JSON 도우미가 없다(오래된 브라우저, 일부 앱 안 브라우저) | 최신 Chrome·Safari·Edge로 연다 |
| 패스키를 모두 잃음 | 2단계를 마칠 수 없다. 마지막 패스키는 화면에서 해제할 수 없으므로(`LAST_PASSKEY_REQUIRED`) 기기를 잃은 경우다 | POL-AUTH-06: 다른 소유자가 본인 확인 뒤 관리자 화면에서 패스키를 초기화하고(`POST /api/v1/admin/admins/{id}:resetPasskeys`, 운영 알림 받는 주소가 있어야 함), 운영자는 다음 로그인 때 1단계 세션으로 새 패스키를 등록한다 |

## 단계

1. 등록 상태를 확인한다(마이그레이션 역할). `<공급자>`는 `kakao` 또는 `google`, `<공개 회원 번호>`는 관리자 화면의 회원 번호다.

   ```sql
   select u.public_id, u.status, i.provider, i.deleted_at as identity_deleted_at, i.last_login_at,
          a.role_code, a.starts_at, a.ends_at
     from app.users u
     left join app.user_identities i on i.user_id = u.id
     left join app.admins a on a.user_id = u.id
    where u.public_id = '<공개 회원 번호>'
    order by a.starts_at desc;
   ```

   로그인할 수 있으려면 `status = 'active'`, 그 공급자의 `identity_deleted_at`이 비어 있고, `starts_at <= now()`이며 `ends_at`이 빈 행이 있어야 한다.

2. API 로그를 본다(CloudWatch Logs, 로그 그룹 `/matfollow/api`). `운영자 로그인 실패: [invalid_token_response] ...`처럼 Spring Security 오류 코드가 함께 나온다.
   - `invalid_client`·`invalid_grant`: 클라이언트 번호·비밀, 콘솔에 등록한 콜백 주소(`https://www.matfollow.com/api/login/oauth2/code/<공급자>`)를 [배포 가이드 5.1](../ops/deployment-guide.md#5-환경-변수와-비밀-값)과 맞춘다.
   - `invalid_id_token`: 발급자(`matfollow.login.issuer-uris`)나 카카오 OpenID Connect 설정이 꺼졌는지 본다.
   - `클라이언트 IP를 읽지 못해`: 앞단 헤더 설정(`matfollow.client-ip.source`)이 실제 앞단과 다르다. 접속기록에 IP가 있어야 해서 로그인을 막는다.
   - 공급자의 사용자 번호(sub)는 로그에 남기지 않는다. 사람을 특정해야 하면 1번 SQL을 쓴다.

3. 한 사람의 세션을 바로 끊어야 하면(기기 분실 등) 그 사람의 모든 세션을 지운다. 운영자를 그만 쓰게 할 거라면 관리자 화면의 해제(`POST /api/v1/admin/admins/{id}:revoke`, 소유자)가 지정을 끝내고 세션을 모두 지운다([0021](../decisions/0021-operator-permission-checks.md)). 지정은 두고 세션만 끊을 때는 아래 SQL을 쓴다. 세션의 `principal_name`은 회원 번호(`users.id`)다.

   ```sql
   delete from auth.spring_session
    where principal_name = (select id::text from app.users where public_id = '<공개 회원 번호>');
   ```

4. 그 운영자의 패스키를 본다(마이그레이션 역할). 패스키 사용자 이름은 회원 번호(`users.id`)다. 공개키 등 검증 값은 읽지 않는다.

   ```sql
   select c.credential_id, c.label, c.created, c.last_used
     from auth.user_credentials c
     join auth.user_entities e on e.id = c.user_entity_user_id
    where e.name = (select id::text from app.users where public_id = '<공개 회원 번호>')
    order by c.created;
   ```

5. 초대 상태를 본다(마이그레이션 역할). 토큰은 DB에 원문으로 없으므로 초대 번호(관리자 화면의 초대 목록)로 찾는다.

   ```sql
   select i.id, i.role_code, i.nickname, i.created_at, i.expires_at, i.accepted_at, i.revoked_at,
          u.public_id as accepted_public_id
     from app.admin_invitations i
     left join app.users u on u.id = i.accepted_user_id
    order by i.created_at desc
    limit 20;
   ```

## 확인

- 패스키를 초기화하면 `action = 'passkey_reset'` 행과 운영 알림 받는 주소마다 `app.mail_outbox`의 `template = 'passkey_reset'` 행이 생긴다.
- 초대로 등록되면 `app.admin_audit_logs`에 초대한 사람 이름으로 `action = 'grant'`, `target_table = 'admins'` 행이 생긴다.
- 그 운영자가 다시 로그인하면 `app.admin_audit_logs`에 `action = 'login'` 행이 생긴다. 패스키 등록·해제는 `passkey_register`·`passkey_delete` 행이 생긴다.
- 패스키 인증까지 마치면 `GET /api/v1/admin/me`의 `factors`가 `["oauth2", "passkey"]`다.
- 세션을 끊었다면 그 사람의 다음 요청이 `401 AUTHENTICATION_REQUIRED`다.

## 이후

- 원인이 설정이면 배포 가이드를 고친다. 계정 탈취가 의심되면 [개인정보 유출 대응](personal-data-breach.md)으로 넘어간다.
