// 로그인 뒤 돌아갈 관리자 주소. 소셜 로그인은 다른 사이트를 거쳐 오므로 탭 안의 sessionStorage에 잠시 둔다.
const KEY = 'matfollow.admin.next'

export function rememberNext(value: unknown): void {
  const path = safeAdminPath(value)
  if (path === '/admin') {
    sessionStorage.removeItem(KEY)
  } else {
    sessionStorage.setItem(KEY, path)
  }
}

/** 저장한 주소를 꺼내고 지운다. 없거나 안전하지 않으면 /admin. */
export function takeNext(): string {
  const path = safeAdminPath(sessionStorage.getItem(KEY))
  sessionStorage.removeItem(KEY)
  return path
}
