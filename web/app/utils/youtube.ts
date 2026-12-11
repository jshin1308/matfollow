// YouTube 플레이어(화면 설계서 2.4). 개인정보 보호 강화 모드(youtube-nocookie.com) 임베드를 쓰고 자동 재생하지 않는다.
// start는 재생을 누르면 그 초부터 시작한다(YouTube IFrame Player 매개변수 `start`).

const VIDEO_ID = /^[A-Za-z0-9_-]{11}$/

export function embedUrl(
  externalId: string | null | undefined,
  startSec?: number | null,
): string | null {
  if (!externalId || !VIDEO_ID.test(externalId)) return null
  const params = new URLSearchParams({ rel: '0' })
  if (startSec && startSec > 0) params.set('start', String(Math.floor(startSec)))
  return `https://www.youtube-nocookie.com/embed/${externalId}?${params.toString()}`
}

/** 검색창에 붙여 넣은 값이 영상 주소처럼 보이는지. 해석은 서버가 한다(FR-FIND-04). */
export function looksLikeUrl(value: string): boolean {
  return /^https?:\/\//i.test(value.trim())
}

/**
 * 관리자 화면 미리보기용 영상 번호. 붙여 넣은 주소에서 바로 플레이어를 띄우려고 흔한 꼴(watch·youtu.be·shorts·live)만 읽는다.
 * 저장할 때의 해석과 검증은 서버(content.VideoLinks)가 한다.
 */
export function youtubeIdFromUrl(value: string): string | null {
  let url: URL
  try {
    url = new URL(value.trim())
  } catch {
    return null
  }
  const host = url.hostname.replace(/^(www\.|m\.)/, '')
  let id: string | null = null
  if (host === 'youtu.be') id = url.pathname.slice(1).split('/')[0] ?? null
  else if (host === 'youtube.com' || host === 'youtube-nocookie.com') {
    id =
      url.pathname === '/watch'
        ? url.searchParams.get('v')
        : (/^\/(?:shorts|live|embed)\/([^/]+)/.exec(url.pathname)?.[1] ?? null)
  }
  return id && VIDEO_ID.test(id) ? id : null
}
