// 공개 페이지 데이터. 서버 렌더링 때도 같은 출처의 /api 프록시로 공개 API를 부른다.
// 없거나 숨긴 자원은 404 화면(PUB-12), 점검 중은 503, 그 밖의 실패는 500 화면으로 보낸다.

interface FetchFailure {
  statusCode?: number
  status?: number
}

export function pageError(error: FetchFailure | null | undefined) {
  const status = error?.statusCode ?? error?.status ?? 500
  return createError({ status: status === 404 || status === 503 ? status : 500, fatal: true })
}

export async function usePublicPage<T>(path: string) {
  const { data, error } = await useFetch<T>(publicApi(path), { key: `public:${path}` })
  if (error.value || !data.value) {
    throw pageError(error.value)
  }
  return data as Ref<T>
}
