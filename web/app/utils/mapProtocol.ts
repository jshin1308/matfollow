// 직접 만든 PMTiles 바탕 지도(pmtiles:// 주소)를 MapLibre가 읽게 프로토콜을 한 번만 등록한다(PMTiles 공식 MapLibre 예제).
let registered = false

export async function registerPmtiles(maplibre: typeof import('maplibre-gl')) {
  if (registered) return
  const { Protocol } = await import('pmtiles')
  maplibre.addProtocol('pmtiles', new Protocol().tile)
  registered = true
}
