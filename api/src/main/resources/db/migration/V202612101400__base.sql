-- 1. 기반: 확장, 공통 함수, 실행 역할의 스키마 사용 권한
-- app 스키마는 Flyway가 만든다(spring.flyway.schemas). 확장은 Cloud SQL 기본 위치인 public에 둔다.

create extension if not exists postgis;
create extension if not exists pg_trgm;

-- 한글 음절을 초성으로 바꾼다. 생성 열에 쓰려고 IMMUTABLE로 둔다.
-- 한글 음절 판단은 정렬 규칙(collation)에 따라 달라지지 않도록 문자 비교가 아니라 코드 값(U+AC00~U+D7A3)으로 한다.
create function app.hangul_initials(p text) returns text
language sql immutable parallel safe strict as $$
  select string_agg(
    case when ascii(ch) between 44032 and 55203
      then substr('ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ', ((ascii(ch) - 44032) / 588) + 1, 1)
      else ch end, '' order by i)
  from (select i, substr(p, i, 1) as ch from generate_series(1, char_length(p)) as i) s
$$;

-- 모든 표의 updated_at을 바꿀 때마다 채운다(BEFORE UPDATE 트리거로 건다).
create function app.set_updated_at() returns trigger
language plpgsql as $$
begin
  new.updated_at := now();
  return new;
end
$$;

-- 쌓기만 하는 표(접속 기록, 상태 이력)의 수정·삭제를 막는다(BEFORE UPDATE OR DELETE 트리거로 건다).
create function app.reject_change() returns trigger
language plpgsql as $$
begin
  raise exception '% is append-only', tg_table_name
    using errcode = 'restrict_violation';
end
$$;

-- 실행 역할은 app 스키마의 객체를 쓸 수만 있다(만들기 권한 없음). 표 권한은 각 표 파일과 grants 파일에서 준다.
grant usage on schema app to ${app_role};
