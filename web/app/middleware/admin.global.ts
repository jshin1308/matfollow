// 관리자 화면의 로그인 단계 안내(화면 설계서 ADM-00, 흐름 F-10). 권한은 서버가 요청마다 확인하고, 여기서는 갈 화면만 고른다.
const PUBLIC_PATHS = new Set(['/admin/login', '/admin/invite'])
const REGISTER_PATH = '/admin/passkeys'
const VERIFY_PATH = '/admin/login/passkey'

export default defineNuxtRouteMiddleware(async (to) => {
  if (!to.path.startsWith('/admin') || PUBLIC_PATHS.has(to.path)) {
    return
  }
  const { load } = useAdminMe()
  const me = await load()
  if (!me) {
    return navigateTo({ path: '/admin/login', query: { next: to.fullPath } })
  }
  if (hasBothFactors(me)) {
    return to.path === REGISTER_PATH || to.path === VERIFY_PATH ? navigateTo('/admin') : undefined
  }
  const step = me.hasPasskey ? VERIFY_PATH : REGISTER_PATH
  return to.path === step ? undefined : navigateTo(step)
})
