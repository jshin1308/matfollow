// 공개 화면의 날짜·시각 표기(화면 설계서 1.3). 서울 시간, `2026. 12. 10.` 꼴.

const dateFormat = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul',
  year: 'numeric',
  month: 'numeric',
  day: 'numeric',
})

/** `2026-12-10`(날짜) 또는 ISO 시각을 `2026. 12. 10.`으로. */
export function formatDate(value: string | null | undefined): string {
  if (!value) return ''
  const date = /^\d{4}-\d{2}-\d{2}$/.test(value)
    ? new Date(`${value}T12:00:00+09:00`)
    : new Date(value)
  return Number.isNaN(date.getTime()) ? '' : dateFormat.format(date)
}

/** 장면 시각(초)을 `12:34` 또는 `1:02:03`으로. */
export function formatScene(seconds: number): string {
  const h = Math.floor(seconds / 3600)
  const m = Math.floor((seconds % 3600) / 60)
  const s = seconds % 60
  const two = (n: number) => String(n).padStart(2, '0')
  return h > 0 ? `${h}:${two(m)}:${two(s)}` : `${m}:${two(s)}`
}

/** `11:30:00` 또는 `11:30`을 `11:30`으로. */
export function formatClock(value: string | null | undefined): string {
  return value ? value.slice(0, 5) : ''
}

/** 미터를 `380m`·`1.2km`로. */
export function formatDistance(meters: number): string {
  return meters < 1000 ? `${Math.round(meters / 10) * 10}m` : `${(meters / 1000).toFixed(1)}km`
}

/** 두 좌표 사이 거리(m, 하버사인). 위치는 기기 안에서만 쓴다(POL-LOC-01). */
export function distanceMeters(
  a: { latitude: number; longitude: number },
  b: { latitude: number; longitude: number },
): number {
  const rad = Math.PI / 180
  const dLat = (b.latitude - a.latitude) * rad
  const dLng = (b.longitude - a.longitude) * rad
  const h =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(a.latitude * rad) * Math.cos(b.latitude * rad) * Math.sin(dLng / 2) ** 2
  return 2 * 6_371_000 * Math.asin(Math.sqrt(h))
}
