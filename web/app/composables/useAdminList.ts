/**
 * 관리자 목록(화면 설계서 4.1 "목록"). 첫 쪽을 읽고 [더 보기]로 `pageToken` 다음 쪽을 잇는다.
 * `path`가 바뀌면(필터·검색어) 처음부터 다시 읽는다. 빈 문자열이면 읽지 않는다(안 보이는 탭).
 */
export function useAdminList<T>(path: () => string) {
  const items = ref<T[]>([]) as Ref<T[]>
  const nextPageToken = ref('')
  const totalSize = ref<number | null>(null)
  const loading = ref(false)
  const error = ref('')

  async function load(append = false) {
    if (!path()) return
    loading.value = true
    error.value = ''
    try {
      const base = path()
      const url =
        append && nextPageToken.value
          ? `${base}${base.includes('?') ? '&' : '?'}pageToken=${encodeURIComponent(nextPageToken.value)}`
          : base
      const page = await apiGet<{ items: T[]; nextPageToken?: string; totalSize?: number }>(url)
      items.value = append ? [...items.value, ...page.items] : page.items
      nextPageToken.value = page.nextPageToken ?? ''
      totalSize.value = page.totalSize ?? null
    } catch (problem) {
      error.value = problemText(problem)
    } finally {
      loading.value = false
    }
  }

  watch(path, () => load(), { immediate: true })

  return {
    items,
    totalSize,
    loading,
    error,
    hasMore: computed(() => nextPageToken.value !== ''),
    reload: () => load(),
    more: () => load(true),
  }
}

/** 질의 문자열 만들기. 빈 값은 뺀다. */
export function query(params: Record<string, string | number | boolean | null | undefined>) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== null && value !== undefined && value !== '') search.set(key, String(value))
  }
  const text = search.toString()
  return text ? `?${text}` : ''
}
