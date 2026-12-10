// https://nuxt.com/docs/api/configuration/nuxt-config
export default defineNuxtConfig({
  compatibilityDate: '2026-12-10',
  devtools: { enabled: true },
  modules: ['@nuxt/eslint'],
  app: {
    head: {
      htmlAttrs: { lang: 'ko' },
      title: '맛팔로우',
    },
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
