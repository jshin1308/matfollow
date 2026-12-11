---
status: accepted
date: 2026-12-11
---

# 공개 웹 화면: 직접 쓴 CSS와 MapLibre, 바탕 지도는 실행 설정으로

## 맥락과 문제

공개 웹(화면 설계서 PUB-01~08·11·12)을 만든다. 화면 설계서 2장은 "Nuxt UI 위에 색 토큰"과 "MapLibre + 직접 만든 PMTiles"를 적었지만, 바탕 지도를 직접 만들고 올리는 일은 돈이 드는 외부 자원(S3·CloudFront)이고 아직 계정이 없다. 화면 부품도 이 서비스에만 있는 것(가게 카드, 아래 시트, 장면 시각, 행동 막대)이 대부분이다.

## 고려한 선택지

- 부품: Nuxt UI(Tailwind 포함) / 직접 쓴 CSS 한 파일(토큰 + 부품)
- 바탕 지도: 직접 만든 PMTiles만 / 키 없는 공개 스타일(OpenFreeMap)을 기본값으로 두고 실행 설정으로 바꿈 / 카카오·네이버 지도 SDK
- 핀: MapLibre 원 층(circle)과 글자 층(symbol) / 클러스터 소스 + HTML 단추 표지(marker)
- 지역 주소: `/area/{시도}/{시군구}`(이름으로 찾기) / `/area/{시·군·구 코드}/{이름}`

## 결정

- **부품은 직접 쓴 CSS 한 파일(`web/app/assets/css/site.css`)이다.** 필요한 부품이 적고 대부분 이 서비스 고유라 Nuxt UI와 Tailwind를 들이면 의존성과 빌드만 늘어난다. 색은 `--mf-*` 토큰 하나로 밝은·어두운 화면 모드를 따른다. 표지 요소는 남색 핀과 같은 색의 장면 시각 칩("▶ 1:35부터", 고정폭 숫자)이다.
- **지도는 MapLibre GL JS 6이고, 바탕 스타일 주소는 실행 설정이다**(`NUXT_PUBLIC_MAP_STYLE_URL`, 어두운 화면은 `NUXT_PUBLIC_MAP_STYLE_DARK_URL`). 기본값은 키 없이 쓰는 OpenFreeMap(positron·dark)이다. PMTiles 프로토콜을 미리 등록해 두어, 직접 만든 PMTiles 스타일(`pmtiles://` 소스)로 바꿀 때 코드를 고치지 않는다. 바탕 지도를 무엇으로 할지는 운영 전에 정한다(최종 보고의 결정 항목).
- MapLibre 6은 작업자 파일을 따로 읽으므로 Vite의 `?worker&url`로 묶은 주소를 `setWorkerUrl`에 넣는다(MapLibre 설치 안내 "Vite"). 지도는 대한민국 둘레 안, 확대 6 이상만 움직인다(국내 가게만, 핀 API의 영역 한도와도 맞음).
- **핀은 GeoJSON 클러스터 소스 + HTML 단추**다. 단추라서 접근 이름("을지로 골목 칼국수, 다녀간 영상 2개")과 키보드 포커스가 생기고, 바탕 스타일에 글꼴(glyphs)이 없어도 묶음 숫자가 보인다.
- 지역 페이지 주소는 **`/area/{시·군·구 코드}/{지역 이름}`**(예: `/area/11140/서울특별시-중구`)이다. 지역 이름표를 따로 두지 않으므로(0031) 코드로 찾고, 이름이 다르면 301로 바로잡는다.
- 길찾기는 카카오맵(웹 주소 `map.kakao.com/link/to/이름,위도,경도`, 앱이 있으면 앱)과 네이버 지도(앱 주소 `nmap://route/public`, 휴대폰만)다. T맵은 공개된 공식 앱 주소 규격을 찾지 못해 넣지 않았다.
- 공유는 Web Share, 안 되면 링크 복사다. 카카오톡 공유는 카카오 앱 키가 있어야 해서 키를 받은 뒤 붙인다. 공유 미리보기 그림(FR-SHARE-02)도 그때 함께 정한다.
- 저장은 `localStorage`(`mf.saved.v1`)에만 둔다. 저장한 가게 화면은 서버가 빈 틀만 그리고, 열 때 가게를 다시 읽어 볼 수 없는 가게를 표시한다.
- 줄인 것: 검색창 자동완성, 데스크톱 왼쪽 패널 안의 검색 결과, 유튜버 필터 목록(출연자 페이지의 "지도에서 보기"로 거는 필터만), 지도 화면 모드 수동 전환, "등록됐지만 확인 중인 영상"과 "등록되지 않은 영상"의 문구 구분(API가 둘 다 404).

### 결과

- 좋은 점: 새 런타임 의존성은 `maplibre-gl`, `pmtiles` 둘이다. 바탕 지도를 바꿔도 코드는 그대로다. 가게 페이지는 자바스크립트 없이도 HTML에 상호·주소·근거·JSON-LD가 있다.
- 나쁜 점: 기본 바탕 지도는 SLA가 없는 외부 무료 서비스다. 운영 전에 직접 만든 PMTiles나 다른 공급자로 바꿔야 한다.
- 확인: `web/e2e/public-site.spec.ts`(지도 홈 목록 = 핀 수, 가게 페이지 서버 렌더링·301·JSON-LD·길찾기, 저장·되돌리기, 영상 링크 찾기, 404·sitemap·robots), 휴대폰 390×844·데스크톱 1280×800 화면 사진.

## 참고

- MapLibre GL JS 설치 안내(Vite 작업자 주소), 예제 "Create and style clusters"
- PMTiles MapLibre 예제(`addProtocol('pmtiles', protocol.tile)`)
- 카카오맵 API 가이드 "지도 URL", NAVER Cloud "Maps URL Scheme"
- YouTube 필수 최소 기능, IFrame Player 매개변수(`start`)
- Nuxt 문서 "Client Components"(`.client` 컴포넌트는 `nextTick` 뒤에 템플릿 ref가 생김)
