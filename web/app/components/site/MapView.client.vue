<script setup lang="ts">
import 'maplibre-gl/dist/maplibre-gl.css'
import type { GeoJSONSource, Map as MapLibreMap, Marker, StyleSpecification } from 'maplibre-gl'
import type { PlaceSummary } from '~/utils/publicApi'

// 지도(화면 설계서 2.3, FR-MAP-01·05·07). MapLibre GL JS로 그리고, 핀은 접근 이름을 가진 HTML 단추로 만든다.
// 가까운 핀은 GeoJSON 소스의 클러스터 기능으로 묶어 숫자 단추로 보인다(MapLibre 예제 "Create and style clusters").
// 바탕 지도 스타일 주소는 실행 설정(NUXT_PUBLIC_MAP_STYLE_URL·NUXT_PUBLIC_MAP_STYLE_DARK_URL)에서 받고, 화면 모드를 따른다.
// 운영의 바탕 지도는 직접 올린 PMTiles 스타일(pmtiles://)이다(결정 기록 0032·0033).

const props = withDefaults(
  defineProps<{
    places: PlaceSummary[]
    center: [number, number]
    zoom: number
    selectedId?: string | null
    interactive?: boolean
  }>(),
  { selectedId: null, interactive: true },
)

const emit = defineEmits<{
  moved: [view: { bbox: [number, number, number, number]; zoom: number; center: [number, number] }]
  select: [publicId: string]
  failed: []
}>()

const config = useRuntimeConfig()
const container = ref<HTMLDivElement | null>(null)
const failed = ref(false)

/** 이 서비스는 국내 가게만 다룬다. 지도는 대한민국 둘레 안에서만 움직인다. */
const KOREA_BOUNDS: [[number, number], [number, number]] = [
  [123.5, 32.5],
  [132.5, 39.5],
]

let map: MapLibreMap | null = null
let maplibre: typeof import('maplibre-gl') | null = null
const markers = new Map<string, Marker>()
const visible = new Set<string>()

type PlacesData = Parameters<GeoJSONSource['setData']>[0]

function geojson(places: PlaceSummary[]): PlacesData {
  return {
    type: 'FeatureCollection',
    features: places.map((p) => ({
      type: 'Feature',
      geometry: { type: 'Point', coordinates: [p.longitude, p.latitude] },
      properties: {
        publicId: p.publicId,
        name: p.name,
        visitCount: p.visitCount,
        closed: p.status === 'closed',
      },
    })),
  }
}

function styleUrl(): string {
  const dark = matchMedia('(prefers-color-scheme: dark)').matches
  const { mapStyleUrl, mapStyleDarkUrl } = config.public
  return (dark && mapStyleDarkUrl) || mapStyleUrl
}

function pinElement(
  publicId: string,
  name: string,
  visitCount: number,
  closed: boolean,
): HTMLElement {
  const button = document.createElement('button')
  button.type = 'button'
  button.className = 'pin'
  button.dataset.closed = String(closed)
  button.dataset.size = visitCount >= 3 ? 'large' : 'normal'
  button.setAttribute('aria-label', siteText.map.pinLabel(name, visitCount, closed))
  button.setAttribute('aria-pressed', String(publicId === props.selectedId))
  button.disabled = !props.interactive
  button.addEventListener('click', (event) => {
    event.stopPropagation()
    emit('select', publicId)
  })
  return button
}

function clusterElement(clusterId: number, count: number, lngLat: [number, number]): HTMLElement {
  const button = document.createElement('button')
  button.type = 'button'
  button.className = 'pin-cluster'
  button.textContent = String(count)
  button.setAttribute('aria-label', siteText.map.clusterLabel(count))
  button.addEventListener('click', async (event) => {
    event.stopPropagation()
    const source = map?.getSource<GeoJSONSource>('places')
    if (!map || !source) return
    const zoom = await source.getClusterExpansionZoom(clusterId)
    map.easeTo({ center: lngLat, zoom })
  })
  return button
}

/** 지금 화면에 보이는 묶음·가게마다 HTML 단추를 붙이고, 사라진 것은 뗀다. */
function updateMarkers() {
  if (!map || !maplibre || !map.getSource('places')) return
  const seen = new Set<string>()
  for (const feature of map.querySourceFeatures('places')) {
    if (feature.geometry.type !== 'Point') continue
    const lngLat = feature.geometry.coordinates as [number, number]
    const p = feature.properties
    const key = p.cluster ? `cluster:${p.cluster_id}` : `place:${p.publicId}`
    if (seen.has(key)) continue
    seen.add(key)
    let marker = markers.get(key)
    if (!marker) {
      const element = p.cluster
        ? clusterElement(Number(p.cluster_id), Number(p.point_count), lngLat)
        : pinElement(
            String(p.publicId),
            String(p.name),
            Number(p.visitCount),
            p.closed === true || p.closed === 'true',
          )
      marker = new maplibre.Marker({ element, anchor: p.cluster ? 'center' : 'bottom' }).setLngLat(
        lngLat,
      )
      markers.set(key, marker)
    }
    if (!visible.has(key)) {
      marker.addTo(map)
      visible.add(key)
    }
  }
  for (const key of [...visible]) {
    if (!seen.has(key)) {
      markers.get(key)?.remove()
      visible.delete(key)
    }
  }
}

function resetMarkers() {
  for (const marker of markers.values()) marker.remove()
  markers.clear()
  visible.clear()
}

function emitMoved() {
  if (!map) return
  const b = map.getBounds()
  const c = map.getCenter()
  emit('moved', {
    bbox: [b.getWest(), b.getSouth(), b.getEast(), b.getNorth()],
    zoom: map.getZoom(),
    center: [c.lng, c.lat],
  })
}

onMounted(async () => {
  // .client 컴포넌트는 붙은 뒤에 그려지므로 한 틱 기다려야 템플릿 ref가 생긴다(Nuxt 문서 "Client Components").
  await nextTick()
  if (!container.value) return
  try {
    // MapLibre 6은 작업자(worker)를 따로 불러온다. Vite에서는 ?worker&url로 한 파일로 묶은 주소를 알려 준다(MapLibre 설치 안내 "Vite").
    const [lib, worker] = await Promise.all([
      import('maplibre-gl'),
      import('maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url'),
    ])
    maplibre = lib
    maplibre.setWorkerUrl(worker.default)
    await registerPmtiles(maplibre)
  } catch {
    failed.value = true
    emit('failed')
    return
  }
  const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)').matches
  map = new maplibre.Map({
    container: container.value,
    style: styleUrl() as string | StyleSpecification,
    center: props.center,
    zoom: props.zoom,
    minZoom: 6,
    maxBounds: KOREA_BOUNDS,
    interactive: props.interactive,
    // 출처 표시는 아래 왼쪽에 따로 붙인다(지도 홈의 목록 시트 위로 올리려고, site.css).
    attributionControl: false,
    fadeDuration: reduceMotion ? 0 : 300,
  })
  let loaded = false
  map.on('error', () => {
    if (!loaded) {
      failed.value = true
      emit('failed')
    }
  })
  // 지도 홈에는 바닥글이 없어 가게 기본 정보의 출처(공공데이터포털)를 지도 출처 표시에 함께 둔다.
  map.addControl(
    new maplibre.AttributionControl({
      compact: true,
      customAttribution: [
        '<a href="https://maplibre.org/" target="_blank" rel="noopener">MapLibre</a>',
        `<a href="https://www.data.go.kr" target="_blank" rel="noopener">${siteText.footer.dataSourceLink}</a>`,
      ],
    }),
    'bottom-left',
  )
  if (props.interactive) {
    map.addControl(new maplibre.NavigationControl({ showCompass: true }), 'top-right')
  }
  map.on('load', () => {
    loaded = true
    if (!map) return
    map.addSource('places', {
      type: 'geojson',
      data: geojson(props.places),
      cluster: true,
      clusterRadius: 48,
      clusterMaxZoom: 15,
    })
    // 소스를 불러오게 하는 보이지 않는 층. 실제 핀은 HTML 단추다.
    map.addLayer({
      id: 'places-anchor',
      type: 'circle',
      source: 'places',
      paint: { 'circle-radius': 0 },
    })
    map.on('data', (e) => {
      if ('sourceId' in e && e.sourceId === 'places' && 'isSourceLoaded' in e && e.isSourceLoaded) {
        updateMarkers()
      }
    })
    map.on('move', updateMarkers)
    map.on('moveend', () => {
      updateMarkers()
      emitMoved()
    })
    emitMoved()
  })
})

watch(
  () => props.places,
  (places) => {
    const source = map?.getSource<GeoJSONSource>('places')
    if (!source) return
    resetMarkers()
    void source.setData(geojson(places)).then(updateMarkers)
  },
)

watch(
  () => props.selectedId,
  (selected) => {
    for (const [key, marker] of markers) {
      if (key.startsWith('place:')) {
        marker.getElement().setAttribute('aria-pressed', String(key === `place:${selected}`))
      }
    }
  },
)

onBeforeUnmount(() => {
  resetMarkers()
  map?.remove()
  map = null
})

function flyTo(center: [number, number], zoom?: number) {
  map?.flyTo({ center, zoom: zoom ?? map.getZoom(), essential: false })
}

function zoomOut() {
  map?.zoomOut()
}

function reload() {
  window.location.reload()
}

defineExpose({ flyTo, zoomOut })
</script>

<template>
  <div class="map-canvas" role="region" :aria-label="siteText.map.region">
    <div ref="container" class="map-canvas" />
    <div v-if="failed" class="map-fallback">
      <p>{{ siteText.map.loadFailed }}</p>
      <button type="button" class="action" @click="reload">{{ siteText.common.retry }}</button>
    </div>
  </div>
</template>
