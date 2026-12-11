import type { Entry } from '~/utils/events'

// 페이지 조회와 들어온 길(FR-EVT-01·02)을 남기고, 페이지를 떠날 때 모인 행동을 보낸다.
const SEARCH_ENGINES = /(^|\.)(google|naver|daum|bing|yahoo|duckduckgo)\./

/** 첫 페이지의 들어온 길. 공유 링크는 ?from=share, 검색 엔진은 referrer로 본다. */
function landingEntry(from: unknown, hasVideo: boolean): Entry {
  if (from === 'share') return 'share'
  if (hasVideo) return 'video_link'
  try {
    const referrer = document.referrer ? new URL(document.referrer).hostname : ''
    if (SEARCH_ENGINES.test(referrer)) return 'search'
  } catch {
    // 읽지 못한 referrer는 직접 들어온 것으로 본다.
  }
  return 'direct'
}

/** 사이트 안에서 옮겨 온 길: 지도 홈·찾기·검색에서 왔는지. */
function innerEntry(previousPath: string): Entry {
  if (previousPath === '/') return 'map'
  if (previousPath.startsWith('/find') || previousPath.startsWith('/v/')) return 'video_link'
  if (previousPath.startsWith('/search')) return 'search'
  return 'direct'
}

const PAGES: [RegExp, string][] = [
  [/^\/$/, 'home'],
  [/^\/p\//, 'place'],
  [/^\/v\//, 'media'],
  [/^\/c\//, 'person'],
  [/^\/area\//, 'area'],
  [/^\/search/, 'search'],
  [/^\/find/, 'find'],
  [/^\/saved/, 'saved'],
  [/^\/contact/, 'contact'],
]

export default defineNuxtPlugin(() => {
  const router = useRouter()
  let previousPath: string | null = null

  router.afterEach((to, from) => {
    if (to.path.startsWith('/admin')) return
    if (previousPath !== null && to.path === previousPath && from.path === to.path) return
    const entry =
      previousPath === null
        ? landingEntry(to.query.from, typeof to.query.v === 'string')
        : innerEntry(previousPath)
    const page = PAGES.find(([pattern]) => pattern.test(to.path))?.[1] ?? 'other'
    trackEvent('page_view', { entry, props: { page } })
    const place = /^\/p\/([0-9a-z]{10})/.exec(to.path)?.[1]
    if (place) trackEvent('place_view', { placeId: place, entry })
    previousPath = to.path
  })

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden') flushEvents()
  })
})
