-- 음식 종류(food_group) 공통 코드: 지도 필터와 가게 편집의 선택지(결정 기록 0036).
-- 한국표준산업분류 음식점업(561)·주점 및 비알코올 음료점업(562)을 화면에 맞게 9개로 묶었다. 주석의 번호는 참고값(결정 기록 0036).
insert into app.common_codes (group_code, code, sort_order) values
  ('food_group', 'korean', 10),           -- 5611 한식 음식점업
  ('food_group', 'chinese', 20),          -- 56121 중식 음식점업
  ('food_group', 'japanese', 30),         -- 56122 일식 음식점업
  ('food_group', 'western', 40),          -- 56123 서양식 음식점업
  ('food_group', 'other_foreign', 50),    -- 56129 기타 외국식 음식점업
  ('food_group', 'snack', 60),            -- 56194 김밥 및 기타 간이 음식점업
  ('food_group', 'chicken_fastfood', 70), -- 56192 피자·햄버거·샌드위치, 56193 치킨 전문점
  ('food_group', 'cafe_dessert', 80),     -- 56191 제과점업, 5622 비알코올 음료점업
  ('food_group', 'pub', 90);              -- 5621 주점업

insert into app.common_code_labels (group_code, code, lang, label) values
  ('food_group', 'korean', 'ko', '한식'),
  ('food_group', 'chinese', 'ko', '중식'),
  ('food_group', 'japanese', 'ko', '일식'),
  ('food_group', 'western', 'ko', '양식'),
  ('food_group', 'other_foreign', 'ko', '아시아·기타 외국식'),
  ('food_group', 'snack', 'ko', '분식'),
  ('food_group', 'chicken_fastfood', 'ko', '치킨·패스트푸드'),
  ('food_group', 'cafe_dessert', 'ko', '카페·디저트'),
  ('food_group', 'pub', 'ko', '주점');
