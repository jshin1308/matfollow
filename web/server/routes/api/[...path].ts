// 브라우저의 /api/** 요청을 Spring API로 그대로 넘긴다(아키텍처 설명서 4.2, 결정 기록 0004).
// 쿠키·Origin 등 요청 헤더와 Set-Cookie·Location 등 응답 헤더를 유지한다.
// 리다이렉트(소셜 로그인 시작·콜백의 302)는 서버에서 따라가지 않고 브라우저에 그대로 돌려준다(fetch redirect: 'manual').
// 대상 주소는 실행 설정 NUXT_API_BASE(기본 http://127.0.0.1:8081/api)다.
export default defineEventHandler((event) => {
  const { apiBase } = useRuntimeConfig(event)
  const path = event.path.replace(/^\/api/, '')
  return proxyRequest(event, `${apiBase}${path}`, { fetchOptions: { redirect: 'manual' } })
})
