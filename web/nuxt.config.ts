// https://nuxt.com/docs/api/configuration/nuxt-config
export default defineNuxtConfig({
  compatibilityDate: '2026-12-10',
  // E2E(Playwright가 PLAYWRIGHT_TEST=1을 넣음)에서는 개발 도구 단추가 화면 사진에 찍히지 않게 끈다.
  devtools: { enabled: !process.env.PLAYWRIGHT_TEST },
  modules: ['@nuxt/eslint'],
  css: ['~/assets/css/admin.css'],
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
    // 관리자 화면은 로그인한 운영자만 쓰므로 브라우저에서만 그린다. 서버 렌더링에서 세션 쿠키를 다루지 않는다.
    '/admin/**': { ssr: false },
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
