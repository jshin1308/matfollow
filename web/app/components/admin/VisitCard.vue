<script setup lang="ts">
// 근거 카드(ADM-11 5·6단계): 장면 시각·메뉴·방문 요약을 쓰고, 체크리스트 5개를 모두 확인하면 공개한다(FR-ADMIN-10~12, POL-CONT-11).
import type { Schemas } from '~/utils/adminText'

const props = defineProps<{
  visit: Schemas['Visit']
  skipReasons: Schemas['Code'][]
  currentTime: () => number | null
}>()
const emit = defineEmits<{ changed: []; seek: [seconds: number] }>()

const SUMMARY_MAX = 200
const CHECKS = [
  { key: 'placeIdentified', label: '가게 특정', help: '상호·위치가 영상과 맞아요' },
  { key: 'sponsorshipChecked', label: '광고 확인', help: '영상의 광고·협찬 표시를 확인했어요' },
  { key: 'domestic', label: '국내', help: '국내 가게예요' },
  { key: 'noConflict', label: '이해관계 없음', help: '가게·출연자와 이해관계가 없어요' },
  {
    key: 'originalSourceChecked',
    label: '원 채널',
    help: '출연자·제작자 본인, 방송사·제작사·프로그램 공식 채널 영상인가요? 재업로드·잘라 올린 영상·모음 영상이면 영상 전체를 "원 채널 영상 아님"으로 제외해요.',
  },
] as const
type CheckKey = (typeof CHECKS)[number]['key']

const can = useCan()
const scene = ref('')
const summary = ref('')
const note = ref('')
const menus = ref<string[]>([])
const newMenu = ref('')
const checks = reactive<Record<CheckKey, boolean>>({
  placeIdentified: false,
  sponsorshipChecked: false,
  domestic: false,
  noConflict: false,
  originalSourceChecked: false,
})
const action = ref<'skip' | 'unlink' | null>(null)
const reason = ref('')
const busy = ref(false)
const message = ref('')

// 서버 값이 바뀔 때(저장 뒤)만 칸을 다시 채운다. 다른 카드를 저장해도 이 카드의 입력은 그대로 남는다.
watch(
  () => props.visit.etag,
  () => {
    scene.value = props.visit.sceneSec == null ? '' : formatScene(props.visit.sceneSec)
    summary.value = props.visit.summary ?? ''
    note.value = props.visit.note ?? ''
    menus.value = props.visit.menus.map((m) => m.name)
  },
  { immediate: true },
)

const editable = computed(() => props.visit.status === 'draft' && can('media.edit'))
const sceneSec = computed(() => parseScene(scene.value))
const sceneInvalid = computed(() => scene.value.trim() !== '' && sceneSec.value === null)
const dirty = computed(
  () =>
    sceneSec.value !== (props.visit.sceneSec ?? null) ||
    summary.value.trim() !== (props.visit.summary ?? '') ||
    note.value.trim() !== (props.visit.note ?? '') ||
    menus.value.join('\n') !== props.visit.menus.map((m) => m.name).join('\n'),
)
const allChecked = computed(() => CHECKS.every((c) => checks[c.key]))
/** 검색 노출 기준(장면·메뉴·요약) 중 빠진 것. 공개는 막지 않고 알리기만 한다. */
const missing = computed(() =>
  [
    sceneSec.value === null ? '장면 시각' : '',
    menus.value.length === 0 ? '메뉴' : '',
    summary.value.trim() === '' ? '방문 요약' : '',
  ].filter(Boolean),
)

function takeScene() {
  const now = props.currentTime()
  if (now === null) {
    message.value = '플레이어의 재생 위치를 읽지 못했어요. 시각을 직접 적어 주세요.'
    return
  }
  scene.value = formatScene(now)
}

function addMenu() {
  const name = newMenu.value.trim()
  if (name && name.length <= 100 && !menus.value.includes(name)) menus.value.push(name)
  newMenu.value = ''
}

function moveMenu(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= menus.value.length) return
  const next = [...menus.value]
  ;[next[index], next[target]] = [next[target]!, next[index]!]
  menus.value = next
}

/** 바뀐 칸을 저장하고 마지막 ETag를 돌려준다. */
async function save(): Promise<string> {
  let etag = props.visit.etag
  if (!dirty.value) return etag
  const updated = await apiWrite<Schemas['Visit']>(
    'PATCH',
    `/api/v1/admin/visits/${props.visit.id}`,
    {
      sceneSec: sceneSec.value,
      summary: summary.value.trim() || null,
      note: note.value.trim() || null,
    },
    etag,
  )
  etag = updated.etag
  if (menus.value.join('\n') !== props.visit.menus.map((m) => m.name).join('\n')) {
    const withMenus = await apiWrite<Schemas['Visit']>(
      'PUT',
      `/api/v1/admin/visits/${props.visit.id}/menus`,
      { menus: menus.value.map((name) => ({ name, sizeCode: null })) },
      etag,
    )
    etag = withMenus.etag
  }
  return etag
}

async function run(task: () => Promise<unknown>) {
  if (sceneInvalid.value) {
    message.value = '장면 시각은 12:34나 1:02:03처럼 적어 주세요.'
    return
  }
  busy.value = true
  message.value = ''
  try {
    await task()
    action.value = null
    reason.value = ''
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
    emit('changed')
  }
}

const saveOnly = () => run(save)
const publish = () =>
  run(async () => {
    const etag = await save()
    await apiWrite('POST', `/api/v1/admin/visits/${props.visit.id}:publish`, { ...checks }, etag)
  })
const decide = () =>
  run(async () => {
    const etag = action.value === 'skip' ? await save() : props.visit.etag
    await apiWrite(
      'POST',
      `/api/v1/admin/visits/${props.visit.id}:${action.value}`,
      { reason: reason.value },
      etag,
    )
  })
</script>

<template>
  <article class="adm-visit" :data-status="visit.status">
    <header class="adm-head">
      <div>
        <h3 class="visit-name">{{ visit.placeName }}</h3>
        <p class="adm-hint">{{ visit.placeAddress }}</p>
      </div>
      <span class="adm-badge" :class="{ 'adm-badge-on': visit.status === 'published' }">
        {{ label(adminLabels.visit, visit.status) }}
        <template v-if="visit.publishedAt"> · {{ shortDateTime(visit.publishedAt) }}</template>
      </span>
    </header>

    <fieldset class="visit-fields" :disabled="!editable || busy">
      <div class="adm-row">
        <label class="adm-field scene">
          <span>장면</span>
          <input
            v-model="scene"
            class="adm-input"
            placeholder="12:34"
            :aria-invalid="sceneInvalid"
            inputmode="numeric"
          />
        </label>
        <button type="button" class="adm-btn adm-end" @click="takeScene">지금 장면 넣기</button>
        <button
          v-if="sceneSec !== null"
          type="button"
          class="adm-btn adm-end"
          @click="emit('seek', sceneSec)"
        >
          그 장면으로
        </button>
      </div>

      <div class="adm-field">
        <span>메뉴</span>
        <ul v-if="menus.length" class="adm-chips">
          <li v-for="(menu, index) in menus" :key="menu">
            {{ menu }}
            <button type="button" :aria-label="`${menu} 앞으로`" @click="moveMenu(index, -1)">
              ↑
            </button>
            <button type="button" :aria-label="`${menu} 뒤로`" @click="moveMenu(index, 1)">
              ↓
            </button>
            <button type="button" :aria-label="`${menu} 빼기`" @click="menus.splice(index, 1)">
              ×
            </button>
          </li>
        </ul>
        <div class="adm-row">
          <input
            v-model="newMenu"
            class="adm-input adm-grow"
            maxlength="100"
            placeholder="메뉴 이름"
            aria-label="메뉴 이름"
            @keydown.enter.prevent="addMenu"
          />
          <button type="button" class="adm-btn" @click="addMenu">메뉴 더하기</button>
        </div>
      </div>

      <label class="adm-field">
        <span
          >방문 요약 <small>{{ summary.length }}/{{ SUMMARY_MAX }}</small></span
        >
        <textarea
          v-model="summary"
          class="adm-input"
          :maxlength="SUMMARY_MAX"
          placeholder="운영자가 직접 쓴 한 줄. 영상 내용을 옮겨 적지 않아요."
        />
      </label>
      <label class="adm-field">
        <span>메모 <small>공개하지 않아요</small></span>
        <input v-model="note" class="adm-input" maxlength="300" />
      </label>
    </fieldset>

    <template v-if="editable">
      <fieldset v-if="can('media.publish')" class="checks">
        <legend>공개 전 확인</legend>
        <label v-for="check in CHECKS" :key="check.key" class="adm-check" :title="check.help">
          <input v-model="checks[check.key]" type="checkbox" />
          <span
            >{{ check.label }} <small class="adm-hint">{{ check.help }}</small></span
          >
        </label>
      </fieldset>
      <p v-if="missing.length" class="adm-hint" role="status">
        검색 노출 기준 미달: {{ missing.join(', ') }} 없음
      </p>
      <div class="adm-row">
        <button
          v-if="can('media.publish')"
          type="button"
          class="adm-btn adm-btn-primary"
          :disabled="busy || !allChecked"
          @click="publish"
        >
          공개
        </button>
        <button type="button" class="adm-btn" :disabled="busy || !dirty" @click="saveOnly">
          저장
        </button>
        <button type="button" class="adm-btn" @click="action = 'skip'">이 가게 제외</button>
      </div>
    </template>
    <div v-else-if="visit.status === 'published' && can('media.edit')" class="adm-row">
      <button type="button" class="adm-btn adm-btn-danger" @click="action = 'unlink'">
        근거 해제
      </button>
    </div>
    <p v-if="visit.skipReason" class="adm-hint">
      사유: {{ skipReasons.find((c) => c.code === visit.skipReason)?.label ?? visit.skipReason }}
    </p>

    <form v-if="action" class="adm-row" @submit.prevent="decide">
      <label class="adm-grow adm-field">
        <span>{{ action === 'skip' ? '제외 사유' : '해제 사유' }}</span>
        <select v-model="reason" class="adm-input" required>
          <option value="" disabled>고르세요</option>
          <option v-for="code in skipReasons" :key="code.code" :value="code.code">
            {{ code.label }}
          </option>
        </select>
      </label>
      <button class="adm-btn adm-btn-danger adm-end" :disabled="busy">
        {{ action === 'skip' ? '제외하기' : '해제하기' }}
      </button>
      <button type="button" class="adm-btn adm-end" @click="action = null">취소</button>
    </form>
    <ProblemNotice v-if="message" :message="message" />
  </article>
</template>

<style scoped>
.visit-name {
  margin: 0;
  font-size: 17px;
}

.visit-fields,
.checks {
  display: grid;
  gap: 10px;
  min-width: 0;
  margin: 0;
  padding: 0;
  border: 0;
}

.checks legend {
  margin-bottom: 4px;
  font-size: 14px;
  font-weight: 600;
}

.scene {
  width: 120px;
}
</style>
