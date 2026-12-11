<script setup lang="ts">
// 가게 고르기(ADM-11 4단계). 우리 가게와 인허가 식당을 함께 찾아 묶음을 나눠 보인다.
// 인허가 식당을 고르면 가게를 만들고, 둘 다 없으면 직접 등록한다(FR-ADMIN-09).
import type { Schemas } from '~/utils/adminText'

const emit = defineEmits<{ pick: [placeId: string] }>()

const can = useCan()
const q = ref('')
const places = ref<Schemas['PlaceSummary'][]>([])
const licenses = ref<Schemas['LicensePlace'][]>([])
const searched = ref('')
const busy = ref(false)
const message = ref('')
const manualOpen = ref(false)
const manual = reactive({
  name: '',
  address: '',
  latitude: '',
  longitude: '',
  confirmedNotInLicense: false,
})

async function search() {
  const value = q.value.trim()
  if (!value) return
  busy.value = true
  message.value = ''
  try {
    const [ours, license] = await Promise.all([
      apiGet<Schemas['PlaceList']>(`/api/v1/admin/places${query({ q: value, pageSize: 5 })}`),
      apiGet<Schemas['LicensePlaceList']>(
        `/api/v1/admin/license-places${query({ q: value, pageSize: 8 })}`,
      ),
    ])
    places.value = ours.items
    licenses.value = license.items
    searched.value = value
    manual.name ||= value
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

async function pickLicense(item: Schemas['LicensePlace']) {
  if (item.linkedPlace) {
    emit('pick', item.linkedPlace)
    return
  }
  await create({ licenseMgmtNo: item.mgmtNo })
}

async function createManual() {
  const latitude = Number(manual.latitude)
  const longitude = Number(manual.longitude)
  await create({
    manual: {
      name: manual.name.trim(),
      address: manual.address.trim(),
      location: { latitude, longitude },
      confirmedNotInLicense: manual.confirmedNotInLicense,
    },
  })
}

async function create(body: Record<string, unknown>) {
  busy.value = true
  message.value = ''
  try {
    const place = await apiPost<Schemas['Place']>('/api/v1/admin/places', body)
    emit('pick', place.publicId)
    manualOpen.value = false
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="adm-form">
    <form class="adm-row" @submit.prevent="search">
      <label class="adm-grow adm-field">
        <span>가게 찾기</span>
        <input
          v-model="q"
          class="adm-input"
          type="search"
          maxlength="100"
          placeholder="상호·별칭"
        />
      </label>
      <button class="adm-btn adm-end" :disabled="busy">찾기</button>
    </form>

    <template v-if="searched">
      <h3 class="pick-group">우리 가게 {{ places.length }}</h3>
      <ul class="adm-picks">
        <li v-for="place in places" :key="place.publicId">
          <button type="button" :disabled="busy" @click="emit('pick', place.publicId)">
            <span>{{ place.name }} · {{ label(adminLabels.place, place.status) }}</span>
            <small>{{ place.address }}</small>
          </button>
        </li>
      </ul>
      <h3 class="pick-group">인허가 식당 {{ licenses.length }}</h3>
      <ul class="adm-picks">
        <li v-for="item in licenses" :key="item.mgmtNo">
          <button type="button" :disabled="busy || !can('place.edit')" @click="pickLicense(item)">
            <span>
              {{ item.name }} · {{ item.open ? '영업' : `폐업 ${item.closedOn ?? ''}` }}
              <span v-if="item.linkedPlace" class="adm-badge">등록됨</span>
            </span>
            <small>{{ item.roadAddress ?? item.jibunAddress }} · {{ item.categoryName }}</small>
          </button>
        </li>
      </ul>
      <button
        v-if="can('place.edit') && !manualOpen"
        type="button"
        class="adm-btn"
        @click="manualOpen = true"
      >
        찾는 가게가 없어요: 직접 등록
      </button>
    </template>

    <form v-if="manualOpen" class="adm-form manual" @submit.prevent="createManual">
      <p class="adm-hint">
        인허가에 없는 가게만 직접 등록해요. 좌표는 지도 서비스에서 가게 위치를 찾아 위도·경도를 옮겨
        적어요.
      </p>
      <label class="adm-field">
        <span>상호</span>
        <input v-model="manual.name" class="adm-input" required maxlength="100" />
      </label>
      <label class="adm-field">
        <span>주소</span>
        <input v-model="manual.address" class="adm-input" required maxlength="300" />
      </label>
      <div class="adm-grid">
        <label class="adm-field">
          <span>위도</span>
          <input
            v-model="manual.latitude"
            class="adm-input"
            inputmode="decimal"
            required
            pattern="-?\d{1,2}(\.\d+)?"
            placeholder="37.5665"
          />
        </label>
        <label class="adm-field">
          <span>경도</span>
          <input
            v-model="manual.longitude"
            class="adm-input"
            inputmode="decimal"
            required
            pattern="-?\d{1,3}(\.\d+)?"
            placeholder="126.9780"
          />
        </label>
      </div>
      <label class="adm-check">
        <input v-model="manual.confirmedNotInLicense" type="checkbox" />
        인허가 목록의 비슷한 가게와 다른 곳임을 확인했어요
      </label>
      <div class="adm-row">
        <button class="adm-btn adm-btn-primary" :disabled="busy">등록하고 연결</button>
        <button type="button" class="adm-btn" @click="manualOpen = false">취소</button>
      </div>
    </form>
    <ProblemNotice v-if="message" :message="message" />
  </div>
</template>

<style scoped>
.pick-group {
  margin: 4px 0 0;
  color: var(--c-muted);
  font-size: 14px;
}

.manual {
  padding: 12px;
  border: 1px dashed var(--c-line);
  border-radius: var(--radius);
}
</style>
