<script setup lang="ts">
import type { CommonCodes, PersonPage, PinCollection, PlaceSummary } from '~/utils/publicApi'

// PUB-01 지도 홈(FR-MAP-01~06). 휴대폰은 지도 전체 + 아래 시트, 넓은 화면은 왼쪽 패널 + 지도.
// 목록과 지도 핀은 같은 요청(영역·필터)의 결과다. 첫 화면 목록은 서버에서 그린다(지도 크기를 1280×800으로 어림한 영역).
definePageMeta({ layout: 'map' })

const route = useRoute()
const router = useRouter()

/** 첫 방문 기본 위치: 서울시청 부근, 확대 13(화면 설계서 PUB-01). */
const SEOUL: [number, number] = [126.978, 37.5665]
const PAGE_SIZE = 20

function queryNumber(name: string, min: number, max: number): number | null {
  const raw = route.query[name]
  const value = typeof raw === 'string' ? Number(raw) : Number.NaN
  return Number.isFinite(value) && value >= min && value <= max ? value : null
}

const initialCenter: [number, number] = [
  queryNumber('lng', 123.5, 132.5) ?? SEOUL[0],
  queryNumber('lat', 32.5, 39.5) ?? SEOUL[1],
]
const initialZoom = queryNumber('z', 6, 19) ?? 13

/** 지도 크기를 어림해 영역을 만든다(MapLibre 타일 512px 기준). 지도가 그려지면 실제 영역으로 바꾼다. */
function approxBbox(center: [number, number], zoom: number): [number, number, number, number] {
  const degPerPx = 360 / (512 * 2 ** zoom)
  const halfW = 640 * degPerPx
  const halfH = 400 * degPerPx * Math.cos((center[1] * Math.PI) / 180)
  return [center[0] - halfW, center[1] - halfH, center[0] + halfW, center[1] + halfH]
}

interface View {
  bbox: [number, number, number, number]
  zoom: number
  center: [number, number]
}

const view = ref<View>({
  bbox: approxBbox(initialCenter, initialZoom),
  zoom: initialZoom,
  center: initialCenter,
})
const pendingView = ref<View | null>(null)
const mapReady = ref(false)
const applyNextMove = ref(false)

const filters = computed(() => ({
  personId: typeof route.query.person === 'string' ? route.query.person : null,
  foodGroup: typeof route.query.food === 'string' ? route.query.food : null,
  openNow: route.query.open === '1',
  savedOnly: route.query.saved === '1',
}))

const {
  data: pins,
  error: pinsError,
  status: pinsStatus,
  refresh,
} = await useAsyncData(
  'map-pins',
  () =>
    $fetch<PinCollection>(publicApi('/map/pins'), {
      query: {
        bbox: view.value.bbox.map((v) => v.toFixed(5)).join(','),
        zoom: Math.floor(view.value.zoom),
        personId: filters.value.personId ?? undefined,
        foodGroup: filters.value.foodGroup ?? undefined,
        openNow: filters.value.openNow || undefined,
      },
    }),
  {
    watch: [
      view,
      () => filters.value.personId,
      () => filters.value.foodGroup,
      () => filters.value.openNow,
    ],
  },
)

const { data: foodCodes } = await useAsyncData('food-codes', () =>
  $fetch<CommonCodes>(publicApi('/common-codes/food_group')).catch(() => null),
)
const { data: person } = await useAsyncData(
  'map-person',
  () =>
    filters.value.personId
      ? $fetch<PersonPage>(
          publicApi(`/people/${encodeURIComponent(filters.value.personId)}`),
        ).catch(() => null)
      : Promise.resolve(null),
  { watch: [() => filters.value.personId] },
)

const { saved } = useSaved()

// 위치는 기기 안에서만 쓴다(POL-LOC-01·02). 페이지를 열 때 권한을 묻지 않는다.
const myLocation = ref<{ latitude: number; longitude: number } | null>(null)
const locationNote = ref<string>(siteText.map.locationReason)
const sort = ref<'visits' | 'distance'>('visits')

const places = computed<PlaceSummary[]>(() => {
  let list = (pins.value?.features ?? []).map(summaryOfPin)
  if (filters.value.savedOnly) {
    const ids = new Set(saved.value.map((s) => s.publicId))
    list = list.filter((p) => ids.has(p.publicId))
  }
  const here = myLocation.value
  if (sort.value === 'distance' && here) {
    // 가까운 순에서도 폐업 가게는 뒤로(POL-DISP-06).
    list = [...list].sort(
      (a, b) =>
        Number(a.status === 'closed') - Number(b.status === 'closed') ||
        distanceMeters(here, a) - distanceMeters(here, b),
    )
  }
  return list
})

const shown = ref(PAGE_SIZE)
watch(places, () => (shown.value = PAGE_SIZE))

const selectedId = computed(() =>
  typeof route.query.place === 'string' ? route.query.place : null,
)
const selected = computed(() => places.value.find((p) => p.publicId === selectedId.value) ?? null)

type Sheet = 'collapsed' | 'half' | 'full'
const sheet = ref<Sheet>('half')
const nextSheet: Record<Sheet, Sheet> = { collapsed: 'half', half: 'full', full: 'collapsed' }

const map = ref<{
  flyTo: (center: [number, number], zoom?: number) => void
  zoomOut: () => void
} | null>(null)

function onMoved(next: View) {
  if (!mapReady.value || applyNextMove.value) {
    // 첫 그리기와 "지도 넓히기"는 바로 반영한다. 그 밖의 이동은 "이 지역 다시 찾기"를 누를 때 반영한다.
    mapReady.value = true
    applyNextMove.value = false
    view.value = next
    pendingView.value = null
    return
  }
  pendingView.value = next
}

async function reloadArea() {
  if (!pendingView.value) return
  view.value = pendingView.value
  pendingView.value = null
  const [lng, lat] = view.value.center
  await router.replace({
    query: {
      ...route.query,
      lat: lat.toFixed(5),
      lng: lng.toFixed(5),
      z: view.value.zoom.toFixed(1),
    },
  })
}

async function setQuery(patch: Record<string, string | undefined>) {
  const query = Object.fromEntries(
    Object.entries({ ...route.query, ...patch }).filter(([, value]) => value !== undefined),
  )
  await router.replace({ query })
}

async function select(publicId: string | null) {
  if (publicId) sheet.value = sheet.value === 'collapsed' ? 'half' : sheet.value
  await router.push({ query: { ...route.query, place: publicId ?? undefined } })
}

function zoomOut() {
  applyNextMove.value = true
  map.value?.zoomOut()
}

function locate() {
  if (!('geolocation' in navigator)) {
    locationNote.value = siteText.map.locationDenied
    return
  }
  navigator.geolocation.getCurrentPosition(
    (position) => {
      myLocation.value = {
        latitude: position.coords.latitude,
        longitude: position.coords.longitude,
      }
      locationNote.value = ''
      sort.value = 'distance'
      applyNextMove.value = true
      map.value?.flyTo([position.coords.longitude, position.coords.latitude], 15)
    },
    () => {
      locationNote.value = siteText.map.locationDenied
    },
    { enableHighAccuracy: false, timeout: 10_000, maximumAge: 60_000 },
  )
}

const hasFilters = computed(() =>
  Boolean(
    filters.value.personId ||
    filters.value.foodGroup ||
    filters.value.openNow ||
    filters.value.savedOnly,
  ),
)

useSiteSeo({ title: siteText.home.title, description: siteText.home.description, path: '/' })
</script>

<template>
  <main class="map-home">
    <div class="map-home-map">
      <ClientOnly>
        <SiteMapView
          ref="map"
          :places="places"
          :center="initialCenter"
          :zoom="initialZoom"
          :selected-id="selectedId"
          @moved="onMoved"
          @select="select"
        />
      </ClientOnly>
    </div>

    <div class="map-tools">
      <div class="chips" role="group" :aria-label="siteText.home.food">
        <button
          v-if="filters.personId"
          type="button"
          class="chip"
          aria-pressed="true"
          :aria-label="siteText.home.removePerson"
          @click="setQuery({ person: undefined })"
        >
          {{ siteText.home.person(person?.name ?? '…') }} ×
        </button>
        <select
          v-if="foodCodes && foodCodes.items.length > 0"
          class="chip"
          :aria-label="siteText.home.food"
          :value="filters.foodGroup ?? ''"
          @change="setQuery({ food: ($event.target as HTMLSelectElement).value || undefined })"
        >
          <option value="">{{ siteText.home.foodAll }}</option>
          <option v-for="code in foodCodes.items" :key="code.code" :value="code.code">
            {{ code.label }}
          </option>
        </select>
        <button
          type="button"
          class="chip"
          :aria-pressed="filters.openNow"
          :title="siteText.home.openNowHelp"
          @click="setQuery({ open: filters.openNow ? undefined : '1' })"
        >
          {{ siteText.home.openNow }}
        </button>
        <button
          v-if="filters.savedOnly"
          type="button"
          class="chip"
          aria-pressed="true"
          @click="setQuery({ saved: undefined })"
        >
          {{ siteText.home.savedOnly }} ×
        </button>
      </div>
      <button
        v-if="pendingView"
        type="button"
        class="action action-primary map-reload"
        @click="reloadArea"
      >
        {{ siteText.map.reload }}
      </button>
    </div>

    <div class="map-locate">
      <p v-if="locationNote" id="locate-note">{{ locationNote }}</p>
      <button type="button" class="action" aria-describedby="locate-note" @click="locate">
        <span aria-hidden="true">◎</span>{{ siteText.map.myLocation }}
      </button>
    </div>

    <section class="panel" :data-sheet="sheet" aria-labelledby="list-title">
      <button
        type="button"
        class="sheet-handle"
        :aria-label="siteText.home.sheetHandle(siteText.home.sheetStates[sheet] ?? '')"
        @click="sheet = nextSheet[sheet]"
      />
      <div class="panel-head">
        <h1 id="list-title">
          <button
            type="button"
            class="panel-title-button"
            @click="sheet = sheet === 'collapsed' ? 'half' : sheet"
          >
            {{ siteText.home.count(places.length) }}
          </button>
        </h1>
        <label v-if="places.length > 1">
          <span class="visually-hidden">{{ siteText.home.sortLabel }}</span>
          <select v-model="sort" class="chip">
            <option value="visits">{{ siteText.home.sortVisits }}</option>
            <option value="distance" :disabled="!myLocation">
              {{ siteText.home.sortDistance }}
            </option>
          </select>
        </label>
      </div>
      <div class="panel-body" aria-live="polite">
        <div v-if="selected" class="selected-place">
          <h2>{{ selected.name }}</h2>
          <p class="meta">
            {{ selected.address }} · {{ siteText.card.visited(selected.visitCount) }}
          </p>
          <span v-if="selected.status === 'closed'" class="badge badge-closed"
            ><span aria-hidden="true">⊘</span>{{ siteText.common.closed }}</span
          >
          <div class="action-row">
            <NuxtLink
              class="action action-primary"
              :to="paths.place(selected.publicId, selected.slug)"
              >{{ siteText.home.openPlace }}</NuxtLink
            >
            <SiteSaveButton :place="selected" />
            <button type="button" class="action" @click="select(null)">
              {{ siteText.home.closeSelection }}
            </button>
          </div>
        </div>

        <SiteStateNotice v-if="pinsError" :message="siteText.common.loadFailed">
          <button type="button" class="action" @click="refresh()">
            {{ siteText.common.retry }}
          </button>
        </SiteStateNotice>
        <SiteStateNotice
          v-else-if="pinsStatus === 'success' && places.length === 0"
          :message="siteText.home.empty"
        >
          <button
            v-if="hasFilters"
            type="button"
            class="action"
            @click="
              setQuery({ person: undefined, food: undefined, open: undefined, saved: undefined })
            "
          >
            {{ siteText.home.clearFilters }}
          </button>
          <button type="button" class="action" @click="zoomOut">{{ siteText.home.zoomOut }}</button>
        </SiteStateNotice>
        <template v-else>
          <p v-if="pins?.truncated" class="meta">{{ siteText.home.truncated }}</p>
          <ul class="card-list">
            <li v-for="place in places.slice(0, shown)" :key="place.publicId">
              <SitePlaceCard
                :place="place"
                :distance="myLocation ? distanceMeters(myLocation, place) : null"
              />
            </li>
          </ul>
          <button
            v-if="places.length > shown"
            type="button"
            class="action page-actions"
            @click="shown += PAGE_SIZE"
          >
            {{ siteText.common.more }}
          </button>
        </template>
      </div>
    </section>
  </main>
</template>
