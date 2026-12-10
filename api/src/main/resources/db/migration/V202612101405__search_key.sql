-- 1-1. 검색 키 함수: 이름에서 공백·기호를 빼고 소문자로 바꾼다.
-- 가게·별칭·인허가 이름의 search_key·initials_key 생성 열이 쓴다(생성 열은 서로 참조할 수 없어 같은 식을 쓴다).
create function app.search_key(p text) returns text
language sql immutable parallel safe strict as $$
  select regexp_replace(lower(p), '[[:space:][:punct:]]', '', 'g')
$$;
