import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import { buildStyle, fontstacks } from './style.ts'

// 직접 올리는 바탕 지도 스타일(결정 기록 0033). node --test로 돈다(npm run test:unit).

const BASE = 'https://www.matfollow.com/map'
const TILES = 'korea-20261210.pmtiles'

describe('buildStyle', () => {
  it('타일은 같은 출처의 PMTiles 파일을 pmtiles:// 주소로 읽는다', () => {
    const style = buildStyle({ baseUrl: BASE, tilesFile: TILES, flavor: 'light' })
    assert.equal(style.version, 8)
    assert.deepEqual(Object.keys(style.sources), ['protomaps'])
    const source = style.sources.protomaps
    assert.equal(source?.type, 'vector')
    assert.equal(
      source && 'url' in source ? source.url : undefined,
      'pmtiles://https://www.matfollow.com/map/tiles/korea-20261210.pmtiles',
    )
  })

  it('OpenStreetMap 출처 표시를 소스에 넣어 지도 출처 칸에 나오게 한다(ODbL)', () => {
    const style = buildStyle({ baseUrl: BASE, tilesFile: TILES, flavor: 'light' })
    const source = style.sources.protomaps
    const attribution = source && 'attribution' in source ? (source.attribution ?? '') : ''
    assert.match(attribution, /href="https:\/\/www\.openstreetmap\.org\/copyright"/)
    assert.match(attribution, /© OpenStreetMap/)
    assert.match(attribution, /Protomaps/)
  })

  it('글꼴과 아이콘도 같은 묶음에서 읽는다(MapLibre는 절대 주소만 받는다)', () => {
    const light = buildStyle({ baseUrl: BASE, tilesFile: TILES, flavor: 'light' })
    assert.equal(light.glyphs, 'https://www.matfollow.com/map/fonts/{fontstack}/{range}.pbf')
    assert.equal(light.sprite, 'https://www.matfollow.com/map/sprites/v4/light')
    const dark = buildStyle({ baseUrl: BASE, tilesFile: TILES, flavor: 'dark' })
    assert.equal(dark.sprite, 'https://www.matfollow.com/map/sprites/v4/dark')
  })

  it('라벨은 한국어 이름(name:ko)을 먼저 쓴다', () => {
    const style = buildStyle({ baseUrl: BASE, tilesFile: TILES, flavor: 'light' })
    assert.ok(style.layers.length > 0)
    assert.match(JSON.stringify(style.layers), /"name:ko"/)
  })

  it('끝의 / 는 하나로 맞춘다', () => {
    const style = buildStyle({ baseUrl: `${BASE}/`, tilesFile: TILES, flavor: 'light' })
    assert.equal(style.glyphs, 'https://www.matfollow.com/map/fonts/{fontstack}/{range}.pbf')
  })

  it('https가 아닌 주소는 거부한다(로컬 확인용 localhost만 http 허용)', () => {
    assert.throws(() =>
      buildStyle({ baseUrl: 'http://www.matfollow.com/map', tilesFile: TILES, flavor: 'light' }),
    )
    assert.throws(() => buildStyle({ baseUrl: 'map', tilesFile: TILES, flavor: 'light' }))
    assert.doesNotThrow(() =>
      buildStyle({ baseUrl: 'http://localhost:8090/map', tilesFile: TILES, flavor: 'light' }),
    )
  })

  it('타일 파일 이름은 korea-YYYYMMDD.pmtiles 꼴만 받는다', () => {
    for (const bad of [
      '../korea.pmtiles',
      'korea.pmtiles',
      'korea-2026121.pmtiles',
      'a/korea-20261210.pmtiles',
    ]) {
      assert.throws(() => buildStyle({ baseUrl: BASE, tilesFile: bad, flavor: 'light' }), bad)
    }
  })
})

describe('fontstacks', () => {
  it('스타일이 쓰는 글꼴 묶음만 고른다', () => {
    const style = buildStyle({ baseUrl: BASE, tilesFile: TILES, flavor: 'light' })
    assert.deepEqual(fontstacks(style), [
      'Noto Sans Italic',
      'Noto Sans Medium',
      'Noto Sans Regular',
    ])
  })
})
