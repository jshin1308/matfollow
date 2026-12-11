// 길찾기 앱으로 넘기기(FR-PLACE-08, 화면 설계서 2.6). 경로 안내는 만들지 않고 목적지(좌표·상호)만 넘긴다. 출발지는 넘기지 않는다.
// - 카카오맵: 웹 주소 `https://map.kakao.com/link/to/이름,위도,경도`(카카오맵 API 가이드 "지도 URL"). 앱이 있으면 앱이 연다.
// - 네이버 지도: 앱 주소 `nmap://route/public?dlat=&dlng=&dname=&appname=`(NAVER Cloud "Maps URL Scheme"). 휴대폰에서만 보인다.

export type DirectionsApp = 'kakao' | 'naver'

export interface Destination {
  name: string
  latitude: number
  longitude: number
}

export function directionsUrl(app: DirectionsApp, to: Destination, appName: string): string {
  if (app === 'kakao') {
    // 이름 안의 쉼표는 구분자와 겹치므로 공백으로 바꾼다.
    const name = encodeURIComponent(to.name.replaceAll(',', ' '))
    return `https://map.kakao.com/link/to/${name},${to.latitude},${to.longitude}`
  }
  const query = new URLSearchParams({
    dlat: String(to.latitude),
    dlng: String(to.longitude),
    dname: to.name,
    appname: appName,
  })
  return `nmap://route/public?${query.toString()}`
}

/** 이 기기에서 고를 수 있는 앱. 네이버 지도 앱 주소는 휴대폰(굵은 포인터)에서만 연다. */
export function availableApps(): DirectionsApp[] {
  const touch = typeof matchMedia === 'function' && matchMedia('(pointer: coarse)').matches
  return touch ? ['kakao', 'naver'] : ['kakao']
}

const DIRECTIONS_STORAGE_NAME = 'mf.directions.v1'

export function rememberedApp(): DirectionsApp | null {
  try {
    const value = localStorage.getItem(DIRECTIONS_STORAGE_NAME)
    return value === 'kakao' || value === 'naver' ? value : null
  } catch {
    return null
  }
}

export function rememberApp(app: DirectionsApp | null) {
  if (app) localStorage.setItem(DIRECTIONS_STORAGE_NAME, app)
  else localStorage.removeItem(DIRECTIONS_STORAGE_NAME)
}
