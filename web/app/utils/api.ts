import type { components } from '~/types/api'

export type AdminMe = components['schemas']['AdminMe']

/** API 오류(RFC 9457 ProblemDetail + code, traceId). API 명세서 6장. */
export class ApiProblem extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    readonly traceId: string | null,
  ) {
    super(code)
  }
}

interface FetchErrorLike {
  response?: { status: number; _data?: unknown }
}

function toProblem(error: unknown): ApiProblem {
  const response = (error as FetchErrorLike).response
  if (!response) {
    return new ApiProblem(0, 'NETWORK', null)
  }
  const data = (response._data ?? {}) as { code?: unknown; traceId?: unknown }
  return new ApiProblem(
    response.status,
    typeof data.code === 'string' ? data.code : 'UNKNOWN',
    typeof data.traceId === 'string' ? data.traceId : null,
  )
}

/** GET. 같은 출처(/api)라 세션 쿠키가 함께 간다. */
export async function apiGet<T>(path: string): Promise<T> {
  try {
    return await $fetch<T>(path, { credentials: 'same-origin' })
  } catch (error) {
    throw toProblem(error)
  }
}

/** 이 세션의 CSRF 토큰. 로그인·패스키 인증으로 세션 번호가 바뀌면 토큰도 바뀌므로 쓰기마다 새로 받는다(API 명세서 7장). */
async function csrfToken(): Promise<{ headerName: string; token: string }> {
  return apiGet<{ headerName: string; token: string }>('/api/v1/csrf')
}

/** 로그인한 세션의 쓰기(POST). CSRF 토큰을 헤더에 붙인다. */
export async function apiPost<T = unknown>(path: string, body?: unknown): Promise<T> {
  const csrf = await csrfToken()
  try {
    return await $fetch<T>(path, {
      method: 'POST',
      credentials: 'same-origin',
      headers: { [csrf.headerName]: csrf.token },
      body: body as Record<string, unknown> | undefined,
    })
  } catch (error) {
    throw toProblem(error)
  }
}

/** 로그인 없는 쓰기(POST). 세션이 없어 CSRF 토큰 대신 서버가 요청 출처를 확인한다. */
export async function publicPost<T = unknown>(path: string, body: unknown): Promise<T> {
  try {
    return await $fetch<T>(path, {
      method: 'POST',
      credentials: 'same-origin',
      body: body as Record<string, unknown>,
    })
  } catch (error) {
    throw toProblem(error)
  }
}

/** 요청 제한에 걸렸는지(429 RATE_LIMITED, TC-AUTH-012). */
export function isRateLimited(error: unknown): boolean {
  return error instanceof ApiProblem && error.status === 429
}

/** 로그인 뒤 돌아올 주소. 관리자 화면 안(`/admin/` 아래)의 경로만 받아 열린 리다이렉트를 막는다. */
export function safeAdminPath(value: unknown): string {
  if (typeof value !== 'string') return '/admin'
  const underAdmin = value === '/admin' || /^\/admin[/?#]/.test(value)
  return underAdmin && !value.includes('\\') ? value : '/admin'
}
