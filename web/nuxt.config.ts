// https://nuxt.com/docs/api/configuration/nuxt-config
export default defineNuxtConfig({
  compatibilityDate: '2026-12-10',
  // E2E(Playwright가 PLAYWRIGHT_TEST=1을 넣음)에서는 개발 도구 단추가 화면 사진에 찍히지 않게 끈다.
  devtools: { enabled: !process.env.PLAYWRIGHT_TEST },
  modules: ['@nuxt/eslint'],
  css: ['~/assets/css/admin.css', '~/assets/css/site.css'],
  app: {
    head: {
      htmlAttrs: { lang: 'ko' },
      title: '맛팔로우',
      meta: [{ name: 'viewport', content: 'width=device-width, initial-scale=1' }],
    },
  },
  runtimeConfig: {
    // 서버에서만 쓰는 Spring API 주소. 실행 때 NUXT_API_BASE로 바꾼다(배포 가이드 5.2).
    apiBase: 'http://127.0.0.1:8081/api',
    public: {
      // 대표 주소(FR-SEO-01). canonical·sitemap·공유 링크에 쓴다. NUXT_PUBLIC_SITE_URL로 바꾼다.
      siteUrl: 'https://www.matfollow.com',
      // 바탕 지도 스타일(MapLibre 스타일 JSON 주소). NUXT_PUBLIC_MAP_STYLE_URL·NUXT_PUBLIC_MAP_STYLE_DARK_URL로 바꾼다.
      // 운영은 직접 올린 지도 묶음(infra/map, 결정 기록 0038)의 https://www.matfollow.com/map/styles/light.json·dark.json이다.
      // 기본값은 로컬 개발용으로, AWS 없이 돌도록 키 없이 쓰는 OpenFreeMap 스타일이다.
      mapStyleUrl: 'https://tiles.openfreemap.org/styles/positron',
      mapStyleDarkUrl: 'https://tiles.openfreemap.org/styles/dark',
    },
  },
  routeRules: {
    // 모든 응답의 보안 헤더(OWASP HTTP Headers Cheat Sheet, 결정 기록 0027). 화면을 다른 사이트의 iframe에 넣지 못하게 하고(클릭재킹),
    // 형식 추측·리퍼러 누출을 막는다. 위치 권한은 같은 출처만(FR-MAP-02). 스크립트 CSP는 Nuxt의 인라인 페이로드 때문에 아직 걸지 않는다.
    '/**': {
      headers: {
        'Content-Security-Policy':
          "frame-ancestors 'none'; base-uri 'self'; object-src 'none'; form-action 'self'",
        'X-Frame-Options': 'DENY',
        'X-Content-Type-Options': 'nosniff',
        'Referrer-Policy': 'strict-origin-when-cross-origin',
        'Permissions-Policy': 'geolocation=(self), camera=(), microphone=(), payment=(), usb=()',
      },
    },
    // 공개 페이지는 CDN이 5분 둔다(아키텍처 설명서 캐시, API의 s-maxage와 같음). 쿠키를 만들지 않는다.
    '/p/**': { headers: { 'Cache-Control': 'public, s-maxage=300' } },
    '/v/**': { headers: { 'Cache-Control': 'public, s-maxage=300' } },
    '/c/**': { headers: { 'Cache-Control': 'public, s-maxage=300' } },
    '/area/**': { headers: { 'Cache-Control': 'public, s-maxage=300' } },
    // 검색 결과·영상 링크 찾기·기기 저장 화면은 검색엔진에 내보내지 않는다(FR-SEO-06).
    '/search': { headers: { 'X-Robots-Tag': 'noindex' } },
    '/find': { headers: { 'X-Robots-Tag': 'noindex' } },
    '/saved': { headers: { 'X-Robots-Tag': 'noindex' } },
    // 관리자 화면은 로그인한 운영자만 쓰므로 브라우저에서만 그린다. 서버 렌더링에서 세션 쿠키를 다루지 않는다.
    '/admin/**': { ssr: false, headers: { 'X-Robots-Tag': 'noindex' } },
  },
  typescript: {
    strict: true,
  },
  eslint: {
    config: {
      // Prettier가 형식을 맡으므로 ESLint 스타일 규칙은 켜지 않는다.
      stylistic: false,
    },
  },
})
