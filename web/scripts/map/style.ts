import { layers, namedFlavor } from '@protomaps/basemaps'
import type { StyleSpecification } from 'maplibre-gl'

// 직접 올리는 바탕 지도의 MapLibre 스타일(결정 기록 0033).
// Protomaps 공식 스타일 생성기(@protomaps/basemaps의 generate_style)와 같은 구성에, 주소만 우리 묶음(/map/)으로 바꾼다.
// MapLibre는 스타일 안의 상대 주소를 풀지 않으므로(sprite는 절대 주소가 아니면 오류) 묶음의 절대 주소를 받아 넣는다.

export type Flavor = 'light' | 'dark'

export interface StyleOptions {
  /** 지도 묶음의 공개 주소. 예: https://www.matfollow.com/map */
  baseUrl: string
  /** tiles/ 아래 PMTiles 파일 이름. 예: korea-20261210.pmtiles */
  tilesFile: string
  flavor: Flavor
}

const SOURCE = 'protomaps'
const TILES_FILE = /^korea-\d{8}\.pmtiles$/
// OpenStreetMap 데이터는 ODbL이라 출처 표시가 필요하다(https://www.openstreetmap.org/copyright).
// Protomaps 공식 스타일 생성기의 출처 문구를 따른다.
const ATTRIBUTION =
  '<a href="https://github.com/protomaps/basemaps" target="_blank" rel="noopener">Protomaps</a> ' +
  '<a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">© OpenStreetMap</a>'

function normalizeBaseUrl(raw: string): string {
  let url: URL
  try {
    url = new URL(raw)
  } catch {
    throw new Error(`지도 묶음 주소가 절대 주소가 아니다: ${raw}`)
  }
  const local =
    url.protocol === 'http:' && (url.hostname === 'localhost' || url.hostname === '127.0.0.1')
  if (url.protocol !== 'https:' && !local) {
    throw new Error(`지도 묶음 주소는 https여야 한다(로컬 확인은 http://localhost만): ${raw}`)
  }
  return url.href.replace(/\/+$/, '')
}

export function buildStyle({ baseUrl, tilesFile, flavor }: StyleOptions): StyleSpecification {
  if (!TILES_FILE.test(tilesFile)) {
    throw new Error(`타일 파일 이름은 korea-YYYYMMDD.pmtiles 꼴이어야 한다: ${tilesFile}`)
  }
  const base = normalizeBaseUrl(baseUrl)
  return {
    version: 8,
    sources: {
      [SOURCE]: {
        type: 'vector',
        url: `pmtiles://${base}/tiles/${tilesFile}`,
        attribution: ATTRIBUTION,
      },
    },
    // 라벨은 name:ko를 먼저 쓴다. 한글은 MapLibre가 브라우저 글꼴로 그리므로(localIdeographFontFamily 기본값)
    // 글꼴 파일(glyphs)은 라틴 문자·숫자에만 쓰인다.
    layers: layers(SOURCE, namedFlavor(flavor), { lang: 'ko' }),
    glyphs: `${base}/fonts/{fontstack}/{range}.pbf`,
    sprite: `${base}/sprites/v4/${flavor}`,
  }
}

/** 스타일의 text-font에 나오는 글꼴 묶음 이름. 묶음에는 이것만 올린다. */
export function fontstacks(style: StyleSpecification): string[] {
  const names = new Set<string>()
  const walk = (value: unknown): void => {
    if (Array.isArray(value)) {
      // ["Noto Sans Regular"]처럼 문자열만 있는 배열이 글꼴 묶음이다. ["get", "min_zoom"] 같은 식은 건너뛴다.
      if (value.length > 0 && value.every((v) => typeof v === 'string') && !isExpression(value)) {
        for (const name of value) names.add(name as string)
        return
      }
      value.forEach(walk)
    }
  }
  for (const layer of style.layers) {
    if ('layout' in layer && layer.layout && 'text-font' in layer.layout) {
      walk(layer.layout['text-font'])
    }
  }
  return [...names].sort()
}

const OPERATORS = new Set(['get', 'case', 'literal', 'step', 'match', 'coalesce'])

function isExpression(value: unknown[]): boolean {
  return typeof value[0] === 'string' && OPERATORS.has(value[0])
}
