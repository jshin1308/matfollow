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
