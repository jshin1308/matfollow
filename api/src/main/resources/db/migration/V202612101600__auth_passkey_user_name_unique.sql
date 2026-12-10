-- 패스키 사용자(auth.user_entities)는 운영자 한 명에 하나다. Spring Security는 이름(name, 운영자 회원 id)으로 찾고 없으면 만드는데
-- (Webauthn4JRelyingPartyOperations), 공식 표에는 이름 고유 제약이 없어 동시에 두 번 만들면 한 운영자의 패스키가 둘로 갈린다.
-- 고유 제약을 더해 DB가 막는다(결정 기록 0020).
alter table auth.user_entities add constraint user_entities_name_key unique (name);
