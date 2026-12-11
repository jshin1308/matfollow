<script setup lang="ts">
// ADM-13 가게 상세(FR-ADMIN-15·19, FR-PLACE-05). 탭은 주소(?tab=)에 남는다. 쓰기는 모두 If-Match로 보낸다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })

type Place = Schemas['Place']
type HourRow = Omit<Schemas['Hour'], 'opensAt' | 'closesAt' | 'memo'> & {
  opensAt: string
  closesAt: string
  memo: string
}
type LinkRow = { service: string; url: string; externalId: string }
type NameRow = { name: string; kind: string; lang: string }

const TABS = {
  basic: '기본',
  names: '별칭',
  hours: '영업시간',
  links: '링크',
  status: '상태 이력',
  restrictions: '노출 조치',
} as const
type Tab = keyof typeof TABS

const route = useRoute()
const can = useCan()
const foodGroups = useCodes('food_group')
const publicId = computed(() => String(route.params.publicId))
const tab = computed<Tab>(() => {
  const value = String(route.query.tab ?? 'basic')
  return value in TABS ? (value as Tab) : 'basic'
})

const place = ref<Place | null>(null)
const basic = reactive({
  name: '',
  address: '',
  adminArea: '',
  locality: '',
  sigunguCode: '',
  latitude: '',
  longitude: '',
  foodGroup: '',
  ownerChangedOn: '',
})
const names = ref<NameRow[]>([])
const hours = ref<HourRow[]>([])
const links = ref<LinkRow[]>([])
const statusEvent = reactive({ status: 'closed', observedOn: seoulToday(), evidence: '' })
const confirmDelete = ref(false)
const busy = ref(false)
const message = ref('')
const notice = ref('')

useHead({ title: () => `${place.value?.name ?? '가게'} | ${loginMessages.productName}` })

function fill(value: Place) {
  place.value = value
  Object.assign(basic, {
    name: value.name,
    address: value.address,
    adminArea: value.adminArea ?? '',
    locality: value.locality ?? '',
    sigunguCode: value.sigunguCode ?? '',
    latitude: value.location ? String(value.location.latitude) : '',
    longitude: value.location ? String(value.location.longitude) : '',
    foodGroup: value.foodGroup ?? '',
    ownerChangedOn: value.ownerChangedOn ?? '',
  })
  names.value = value.names.map((n) => ({ name: n.name, kind: n.kind, lang: n.lang ?? '' }))
  hours.value = value.hours.map((h) => ({
    ...h,
    opensAt: h.opensAt?.slice(0, 5) ?? '',
    closesAt: h.closesAt?.slice(0, 5) ?? '',
    memo: h.memo ?? '',
  }))
  links.value = value.links.map((l) => ({
    service: l.service,
    url: l.url,
    externalId: l.externalId ?? '',
  }))
}

async function load() {
  message.value = ''
  try {
    fill(await apiGet<Place>(`/api/v1/admin/places/${publicId.value}`))
  } catch (error) {
    message.value = problemText(error)
  }
}
watch(publicId, load, { immediate: true })

async function write(method: 'PATCH' | 'PUT' | 'POST', path: string, body: unknown, done: string) {
  if (!place.value) return
  busy.value = true
  message.value = ''
  notice.value = ''
  try {
    fill(
      await apiWrite<Place>(
        method,
        `/api/v1/admin/places/${publicId.value}${path}`,
        body,
        place.value.etag,
      ),
    )
    notice.value = done
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

/** 바뀐 칸만 보낸다(JSON Merge Patch). 빈 칸은 null로 지운다. */
function saveBasic() {
  const current = place.value
  if (!current) return
  const patch: Record<string, unknown> = {}
  const text = (value: string) => value.trim() || null
  if (basic.name.trim() !== current.name) patch.name = basic.name.trim()
  if (basic.address.trim() !== current.address) patch.address = basic.address.trim()
  for (const key of [
    'adminArea',
    'locality',
    'sigunguCode',
    'foodGroup',
    'ownerChangedOn',
  ] as const) {
    if (text(basic[key]) !== (current[key] ?? null)) patch[key] = text(basic[key])
  }
  const lat = Number(basic.latitude)
  const lng = Number(basic.longitude)
  if (
    basic.latitude !== '' &&
    basic.longitude !== '' &&
    (lat !== current.location?.latitude || lng !== current.location?.longitude)
  ) {
    patch.location = { latitude: lat, longitude: lng }
  }
  if (Object.keys(patch).length === 0) {
    notice.value = '바뀐 칸이 없어요.'
    return
  }
  return write('PATCH', '', patch, '저장했어요.')
}

const verifyToday = () => write('PATCH', '', { verified: true }, '오늘 확인한 것으로 기록했어요.')

const saveNames = () =>
  write(
    'PUT',
    '/names',
    {
      names: names.value
        .filter((n) => n.name.trim())
        .map((n) => ({ name: n.name.trim(), kind: n.kind, lang: n.lang.trim() || null })),
    },
    '별칭을 저장했어요.',
  )

const saveHours = () =>
  write(
    'PUT',
    '/hours',
    {
      hours: hours.value.map((h) => ({
        weekday: h.weekday,
        opensAt: h.dayOff ? null : h.opensAt || null,
        closesAt: h.dayOff ? null : h.closesAt || null,
        closesNextDay: !h.dayOff && h.closesNextDay,
        dayOff: h.dayOff,
        memo: h.memo.trim() || null,
      })),
    },
    '영업시간을 저장했어요.',
  )

const saveLinks = () =>
  write(
    'PUT',
    '/links',
    {
      links: links.value
        .filter((l) => l.url.trim())
        .map((l) => ({
          service: l.service,
          url: l.url.trim(),
          externalId: l.externalId.trim() || null,
        })),
    },
    '링크를 저장했어요.',
  )

const addStatus = () =>
  write(
    'POST',
    '/status-events',
    {
      status: statusEvent.status,
      observedOn: statusEvent.observedOn,
      evidence: statusEvent.evidence.trim() || null,
    },
    '상태 기록을 더했어요.',
  )

async function remove() {
  if (!place.value) return
  busy.value = true
  message.value = ''
  try {
    await apiWrite('DELETE', `/api/v1/admin/places/${publicId.value}`, undefined, place.value.etag)
    await navigateTo('/admin/places')
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
    confirmDelete.value = false
  }
}
</script>

<template>
  <div class="adm-page">
    <NuxtLink to="/admin/places" class="adm-hint">← 가게 목록</NuxtLink>
    <template v-if="place">
      <div class="adm-head">
        <div>
          <h1>{{ place.name }}</h1>
          <p class="adm-hint">
            {{ label(adminLabels.placeSource, place.source) }}
            <template v-if="place.licenseMgmtNo"> · 인허가 {{ place.licenseMgmtNo }}</template>
            · {{ label(adminLabels.place, place.status) }} · 마지막 확인
            {{ place.verifiedAt ? shortDateTime(place.verifiedAt) : '없음' }}
          </p>
        </div>
        <div class="adm-row">
          <a
            v-if="!place.deletedAt"
            class="adm-btn"
            :href="`/p/${place.publicId}/${place.slug}`"
            target="_blank"
            rel="noopener"
          >
            공개 페이지 보기
          </a>
          <button
            v-if="can('place.edit')"
            type="button"
            class="adm-btn"
            :disabled="busy"
            @click="verifyToday"
          >
            오늘 확인함
          </button>
        </div>
      </div>
      <p v-if="place.deletedAt" class="notice notice-error" role="status">
        휴지통에 있는 가게예요({{ shortDateTime(place.deletedAt) }}).
      </p>

      <nav class="adm-tabs" aria-label="가게 정보">
        <NuxtLink
          v-for="(name, key) in TABS"
          :key="key"
          :to="{ query: { tab: key } }"
          :aria-current="tab === key ? 'page' : undefined"
        >
          {{ name }}
        </NuxtLink>
      </nav>
      <ProblemNotice v-if="message" :message="message" />
      <p v-if="notice" class="notice" role="status">{{ notice }}</p>

      <fieldset class="tab-body" :disabled="!can('place.edit') || busy">
        <form v-if="tab === 'basic'" class="adm-form" @submit.prevent="saveBasic">
          <div class="adm-grid">
            <label class="adm-field">
              <span>상호</span>
              <input v-model="basic.name" class="adm-input" required maxlength="100" />
            </label>
            <label class="adm-field">
              <span>시·도</span>
              <input v-model="basic.adminArea" class="adm-input" maxlength="50" />
            </label>
            <label class="adm-field">
              <span>시·군·구</span>
              <input v-model="basic.locality" class="adm-input" maxlength="50" />
            </label>
            <label class="adm-field">
              <span>시군구 코드</span>
              <input
                v-model="basic.sigunguCode"
                class="adm-input"
                inputmode="numeric"
                pattern="[0-9]{5}"
                maxlength="5"
              />
            </label>
          </div>
          <label class="adm-field">
            <span>주소</span>
            <input v-model="basic.address" class="adm-input" required maxlength="300" />
          </label>
          <div class="adm-grid">
            <label class="adm-field">
              <span>위도</span>
              <input v-model="basic.latitude" class="adm-input" inputmode="decimal" />
            </label>
            <label class="adm-field">
              <span>경도 <small>옮기면 좌표 출처가 직접 입력이 돼요</small></span>
              <input v-model="basic.longitude" class="adm-input" inputmode="decimal" />
            </label>
            <label v-if="foodGroups.length" class="adm-field">
              <span>음식 종류</span>
              <select v-model="basic.foodGroup" class="adm-input">
                <option value="">정하지 않음</option>
                <option v-for="code in foodGroups" :key="code.code" :value="code.code">
                  {{ code.label }}
                </option>
              </select>
            </label>
            <label class="adm-field">
              <span>업주 변경일</span>
              <input v-model="basic.ownerChangedOn" class="adm-input" type="date" />
            </label>
          </div>
          <p class="adm-hint">
            업태 {{ place.businessType ?? '없음' }} · 좌표 출처 {{ place.coordSource ?? '없음' }}
          </p>
          <div class="adm-row">
            <button class="adm-btn adm-btn-primary">저장</button>
          </div>
        </form>

        <form v-else-if="tab === 'names'" class="adm-form" @submit.prevent="saveNames">
          <p class="adm-hint">간판 이름·줄임말을 적으면 검색에 걸려요.</p>
          <div v-for="(row, index) in names" :key="index" class="adm-row">
            <input
              v-model="row.name"
              class="adm-input adm-grow"
              maxlength="100"
              :aria-label="`별칭 ${index + 1}`"
            />
            <select v-model="row.kind" class="adm-input row-kind" aria-label="종류">
              <option value="alias">별칭</option>
              <option value="translation">번역 이름</option>
            </select>
            <button type="button" class="adm-btn" @click="names.splice(index, 1)">빼기</button>
          </div>
          <div class="adm-row">
            <button
              type="button"
              class="adm-btn"
              @click="names.push({ name: '', kind: 'alias', lang: '' })"
            >
              별칭 더하기
            </button>
            <button class="adm-btn adm-btn-primary">저장</button>
          </div>
        </form>

        <form v-else-if="tab === 'hours'" class="adm-form" @submit.prevent="saveHours">
          <p class="adm-hint">
            요일마다 시간대를 여러 개 둘 수 있어요. 자정을 넘겨 닫으면 "다음 날"을 켜요.
          </p>
          <div v-for="(row, index) in hours" :key="index" class="adm-row hour-row">
            <select v-model.number="row.weekday" class="adm-input row-day" aria-label="요일">
              <option v-for="day in 7" :key="day" :value="day">
                {{ adminLabels.weekday[day] }}
              </option>
            </select>
            <label class="adm-check"><input v-model="row.dayOff" type="checkbox" />휴무</label>
            <template v-if="!row.dayOff">
              <input
                v-model="row.opensAt"
                class="adm-input row-time"
                type="time"
                aria-label="여는 시각"
                required
              />
              <span>~</span>
              <input
                v-model="row.closesAt"
                class="adm-input row-time"
                type="time"
                aria-label="닫는 시각"
                required
              />
              <label class="adm-check"
                ><input v-model="row.closesNextDay" type="checkbox" />다음 날</label
              >
            </template>
            <input
              v-model="row.memo"
              class="adm-input adm-grow"
              maxlength="200"
              placeholder="메모(브레이크 타임 등)"
              aria-label="메모"
            />
            <button type="button" class="adm-btn" @click="hours.splice(index, 1)">빼기</button>
          </div>
          <div class="adm-row">
            <button
              type="button"
              class="adm-btn"
              @click="
                hours.push({
                  weekday: 1,
                  opensAt: '11:00',
                  closesAt: '21:00',
                  closesNextDay: false,
                  dayOff: false,
                  memo: '',
                })
              "
            >
              시간대 더하기
            </button>
            <button class="adm-btn adm-btn-primary">저장</button>
          </div>
        </form>

        <form v-else-if="tab === 'links'" class="adm-form" @submit.prevent="saveLinks">
          <p class="adm-hint">https 주소만, 서비스마다 그 서비스의 주소만 받아요.</p>
          <div v-for="(row, index) in links" :key="index" class="adm-row">
            <select v-model="row.service" class="adm-input row-kind" aria-label="서비스">
              <option v-for="(name, code) in adminLabels.linkService" :key="code" :value="code">
                {{ name }}
              </option>
            </select>
            <input
              v-model="row.url"
              class="adm-input adm-grow"
              type="url"
              maxlength="500"
              required
              :aria-label="`링크 주소 ${index + 1}`"
            />
            <button type="button" class="adm-btn" @click="links.splice(index, 1)">빼기</button>
          </div>
          <div class="adm-row">
            <button
              type="button"
              class="adm-btn"
              @click="links.push({ service: 'naver_map', url: '', externalId: '' })"
            >
              링크 더하기
            </button>
            <button class="adm-btn adm-btn-primary">저장</button>
          </div>
        </form>

        <div v-else-if="tab === 'status'" class="adm-form">
          <form class="adm-row" @submit.prevent="addStatus">
            <label class="adm-field">
              <span>상태</span>
              <select v-model="statusEvent.status" class="adm-input">
                <option v-for="(name, code) in adminLabels.place" :key="code" :value="code">
                  {{ name }}
                </option>
              </select>
            </label>
            <label class="adm-field">
              <span>확인한 날</span>
              <input
                v-model="statusEvent.observedOn"
                class="adm-input"
                type="date"
                :max="seoulToday()"
                required
              />
            </label>
            <label class="adm-field adm-grow">
              <span>근거 <small>인허가 변경일, 공식 SNS 주소, 문의 번호 등</small></span>
              <input v-model="statusEvent.evidence" class="adm-input" maxlength="300" />
            </label>
            <button class="adm-btn adm-btn-primary adm-end">상태 기록 추가</button>
          </form>
          <p class="adm-hint">상태 기록은 쌓기만 하고 고치거나 지울 수 없어요.</p>
          <div class="adm-table-wrap">
            <table class="adm-table">
              <thead>
                <tr>
                  <th>확인한 날</th>
                  <th>상태</th>
                  <th>출처</th>
                  <th>근거</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="event in place.statusEvents" :key="event.id">
                  <td>{{ event.observedOn }}</td>
                  <td>{{ label(adminLabels.place, event.status) }}</td>
                  <td>{{ event.source }}</td>
                  <td>{{ event.evidence }}</td>
                </tr>
                <tr v-if="place.statusEvents.length === 0">
                  <td colspan="4" class="adm-empty">기록이 없어요.</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </fieldset>
      <AdminRestrictionPanel v-if="tab === 'restrictions'" :public-id="publicId" />

      <section v-if="can('place.delete') && !place.deletedAt" class="adm-section">
        <h2>휴지통으로</h2>
        <p class="adm-hint">공개 근거가 있으면 먼저 근거를 해제해야 해요.</p>
        <div class="adm-row">
          <button
            v-if="!confirmDelete"
            type="button"
            class="adm-btn adm-btn-danger"
            @click="confirmDelete = true"
          >
            가게 지우기
          </button>
          <template v-else>
            <button type="button" class="adm-btn adm-btn-danger" :disabled="busy" @click="remove">
              휴지통으로 보내기
            </button>
            <button type="button" class="adm-btn" @click="confirmDelete = false">취소</button>
          </template>
        </div>
      </section>
    </template>
    <ProblemNotice v-else-if="message" :message="message" />
  </div>
</template>

<style scoped>
.tab-body {
  min-width: 0;
  margin: 0;
  padding: 0;
  border: 0;
}

.row-kind {
  width: 160px;
}

.row-day {
  width: 76px;
}

.row-time {
  width: 140px;
}
</style>
