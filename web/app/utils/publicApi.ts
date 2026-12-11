import type { components } from '~/types/api'

// 공개 API 응답 타입(API 계약에서 만든 타입의 별칭). API 명세서 8.2·8.3.
type Schemas = components['schemas']
export type PinCollection = Schemas['PinCollection']
export type Pin = Schemas['Pin']
export type PlaceCard = Schemas['PlaceCard']
export type PlacePage = Schemas['PlacePage']
export type OpeningHour = Schemas['OpeningHour']
export type PlaceLink = Schemas['PlaceLink']
export type VisitView = Schemas['VisitView']
export type MediaPage = Schemas['MediaPage']
export type PersonPage = Schemas['PersonPage']
export type AreaPage = Schemas['AreaPage']
export type SearchResult = Schemas['SearchResult']
export type SiteDocument = Schemas['SiteDocument']
export type CommonCodes = Schemas['CommonCodes']
export type SitemapEntries = Schemas['SitemapEntries']

/** 가게 카드에 쓰는 최소 정보. 지도 핀과 목록 카드가 같은 모양을 쓴다. */
export interface PlaceSummary {
  publicId: string
  slug: string
  name: string
  address: string
  status: string
  visitCount: number
  foodGroup: string | null
  longitude: number
  latitude: number
}

export function summaryOfPin(pin: Pin): PlaceSummary {
  const [longitude = 0, latitude = 0] = pin.geometry.coordinates
  return { publicId: pin.id, ...pin.properties, longitude, latitude }
}

export function summaryOfCard(card: PlaceCard): PlaceSummary {
  return {
    publicId: card.publicId,
    slug: card.slug,
    name: card.name,
    address: card.address,
    status: card.status,
    visitCount: card.visitCount,
    foodGroup: card.foodGroup,
    longitude: card.location.longitude,
    latitude: card.location.latitude,
  }
}

/** 지역 이름의 주소 부분. 띄어쓰기는 하이픈으로(예: 서울특별시-중구). */
export function areaSlug(name: string): string {
  return name.trim().replace(/\s+/g, '-')
}

/** 공개 페이지 주소(정보 구조도 3.1). 이름 부분은 API가 준 slug를 쓴다. */
export const paths = {
  place: (publicId: string, slug: string) => `/p/${publicId}/${encodeURIComponent(slug)}`,
  media: (publicId: string) => `/v/${publicId}`,
  person: (publicId: string, slug: string) => `/c/${publicId}/${encodeURIComponent(slug)}`,
  area: (code: string, name: string) => `/area/${code}/${encodeURIComponent(areaSlug(name))}`,
}

/** 공개 API GET 주소. 서버 렌더링 때도 같은 출처의 /api 프록시를 거친다. */
export function publicApi(path: string): string {
  return `/api/v1${path}`
}
