import type { components } from '~/types/api'

export type AdminMe = components['schemas']['AdminMe']

/** API 오류(RFC 9457 ProblemDetail + code, traceId). API 명세서 6장. */
export class ApiProblem extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    readonly traceId: string | null,
    /** 서버가 쓴 한국어 설명(ProblemDetail.detail). 관리자 화면은 이 문장을 그대로 보여 준다. */
    readonly detail: string | null = null,
    /** 칸별 오류(VALIDATION_FAILED의 errors[]). */
    readonly fieldErrors: { field: string; code: string }[] = [],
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
  const data = (response._data ?? {}) as {
    code?: unknown
    traceId?: unknown
    detail?: unknown
    errors?: unknown
  }
  const errors = Array.isArray(data.errors)
    ? data.errors.filter(
        (item): item is { field: string; code: string } =>
          typeof item?.field === 'string' && typeof item?.code === 'string',
      )
    : []
  return new ApiProblem(
    response.status,
    typeof data.code === 'string' ? data.code : 'UNKNOWN',
    typeof data.traceId === 'string' ? data.traceId : null,
    typeof data.detail === 'string' ? data.detail : null,
    errors,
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
  return apiWrite<T>('POST', path, body)
}

type WriteMethod = 'POST' | 'PUT' | 'PATCH' | 'DELETE'

/**
 * 로그인한 세션의 쓰기. CSRF 토큰을 붙이고, `etag`를 주면 `If-Match`로 보내 동시 수정을 막는다(API 명세서 5장, RFC 9110 13.1.1).
 * PATCH는 JSON Merge Patch(RFC 7396) 형식으로 보낸다.
 */
export async function apiWrite<T = unknown>(
  method: WriteMethod,
  path: string,
  body?: unknown,
  etag?: string,
): Promise<T> {
  const csrf = await csrfToken()
  const headers: Record<string, string> = { [csrf.headerName]: csrf.token }
  if (etag) headers['If-Match'] = etag
  if (method === 'PATCH') headers['Content-Type'] = 'application/merge-patch+json'
  try {
    return await $fetch<T>(path, {
      method,
      credentials: 'same-origin',
      headers,
      body: method === 'PATCH' ? JSON.stringify(body ?? {}) : (body as Record<string, unknown>),
    })
  } catch (error) {
    throw toProblem(error)
  }
}

/** 관리자 화면에 보일 오류 문장. 서버 설명을 쓰고, 없으면 일반 문장. */
export function problemText(error: unknown): string {
  if (error instanceof ApiProblem) {
    if (error.status === 412)
      return '다른 운영자가 먼저 고쳤어요. 새로 불러온 뒤 다시 저장해 주세요.'
    if (error.status === 0) return '서버에 연결하지 못했어요. 네트워크를 확인해 주세요.'
    if (error.detail) return error.detail
  }
  return '처리하지 못했어요. 잠시 뒤 다시 시도해 주세요.'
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
