// @ts-check
import prettier from 'eslint-config-prettier/flat'
import withNuxt from './.nuxt/eslint.config.mjs'

export default withNuxt(
  {
    files: ['**/*.vue'],
    rules: {
      // XSS 방지: 신뢰할 수 없는 HTML을 그대로 넣는 v-html은 쓰지 않는다.
      'vue/no-v-html': 'error',
    },
  },
  prettier,
)
