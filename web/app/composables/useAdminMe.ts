import { ApiProblem, apiGet, type AdminMe } from '~/utils/api'

/** 내 운영자 정보(GET /api/v1/admin/me). 로그인하지 않았으면 null. */
export function useAdminMe() {
  const me = useState<AdminMe | null>('admin-me', () => null)

  async function load(): Promise<AdminMe | null> {
    try {
      me.value = await apiGet<AdminMe>('/api/v1/admin/me')
    } catch (error) {
      if (error instanceof ApiProblem && error.status === 401) {
        me.value = null
      } else {
        throw error
      }
    }
    return me.value
  }

  return { me, load }
}

/** 두 요소(소셜 로그인 + 패스키)를 거쳤는지. */
export function hasBothFactors(me: AdminMe): boolean {
  return me.factors.includes('oauth2') && me.factors.includes('passkey')
}
