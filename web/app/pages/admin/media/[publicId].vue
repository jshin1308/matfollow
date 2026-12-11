<script setup lang="ts">
// ADM-11 근거 등록(FR-ADMIN-06~14). 링크 → 영상 정보 → 출연자 → 가게 연결 → 장면·메뉴·요약 → 체크리스트 공개를 한 화면에서 위에서 아래로 한다.
// 주소가 /admin/media/new면 새 콘텐츠를 만들고, 저장하면 그 콘텐츠 주소로 옮긴다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })

type Performer = Schemas['Performer']

/** 직전 입력값(채널·프로그램·출연자)을 다음 항목에 미리 채운다(화면 설계서 ADM-11). 이 기기에만 둔다. */
const LAST_INPUT_STORAGE_NAME = 'mf.admin.last-media.v1'

const route = useRoute()
const can = useCan()
const skipReasons = useCodes('skip_reason')

const publicId = computed(() => String(route.params.publicId))
const isNew = computed(() => publicId.value === 'new')
useHead({
  title: () => `${isNew.value ? '새 콘텐츠' : '근거 등록'} | ${loginMessages.productName}`,
})

const media = ref<Schemas['Media'] | null>(null)
const channels = ref<Schemas['Channel'][]>([])
const programs = ref<Schemas['Program'][]>([])
const form = reactive({
  url: typeof route.query.url === 'string' ? route.query.url : '',
  title: '',
  channelId: null as number | null,
  programId: null as number | null,
  publishedOn: '',
  sponsored: false,
  sponsorNote: '',
})
const people = ref<Performer[]>([])
const newChannel = reactive({ open: false, name: '', handle: '', original: false })
const skip = reactive({ open: false, reason: '', note: '' })
const busy = ref(false)
const message = ref('')
const notice = ref('')

const videoId = computed(
  () => media.value?.externalId ?? (form.url ? youtubeIdFromUrl(form.url) : null),
)
const playerSrc = computed(() =>
  videoId.value
    ? `https://www.youtube-nocookie.com/embed/${videoId.value}?enablejsapi=1&rel=0&playsinline=1&origin=${encodeURIComponent(window.location.origin)}`
    : null,
)
const frame = ref<HTMLIFrameElement | null>(null)
const player = useYouTubePlayer(frame)
const editable = computed(() => can('media.edit') && media.value?.status !== 'skipped')

async function loadChannels() {
  channels.value = (
    await apiGet<Schemas['ChannelList']>('/api/v1/admin/channels?pageSize=100')
  ).items
}

watch(
  () => form.channelId,
  async (channelId, previous) => {
    programs.value = channelId
      ? (await apiGet<Schemas['ProgramList']>(`/api/v1/admin/programs${query({ channelId })}`))
          .items
      : []
    if (previous !== undefined && previous !== null) form.programId = null
    if (people.value.length === 0) fillPeople()
  },
)

watch(
  () => form.programId,
  () => {
    if (people.value.length === 0) fillPeople()
  },
)

/** 프로그램 고정 출연자 → 채널 대표 순으로 자동으로 채운다(화면 설계서 ADM-11 3단계). */
function fillPeople() {
  const program = programs.value.find((p) => p.id === form.programId)
  const channel = channels.value.find((c) => c.id === form.channelId)
  const hosts = program?.hosts.length ? program.hosts : channel?.owner ? [channel.owner] : []
  people.value = hosts.map((h) => ({ publicId: h.publicId, name: h.name, role: 'host' }))
}

function fillForm(value: Schemas['Media']) {
  form.url = value.url
  form.title = value.title ?? ''
  form.channelId = value.channelId
  form.programId = value.programId ?? null
  form.publishedOn = value.publishedOn
  form.sponsored = value.sponsored
  form.sponsorNote = value.sponsorNote ?? ''
  people.value = value.people.map((p) => ({ ...p }))
}

async function load() {
  message.value = ''
  try {
    await loadChannels()
    if (isNew.value) {
      media.value = null
      const last = JSON.parse(localStorage.getItem(LAST_INPUT_STORAGE_NAME) ?? 'null') as {
        channelId?: number
        programId?: number | null
        people?: Performer[]
      } | null
      if (last?.channelId && channels.value.some((c) => c.id === last.channelId)) {
        form.channelId = last.channelId
        await nextTick()
        form.programId = last.programId ?? null
        people.value = last.people ?? []
      }
      return
    }
    const loaded = await apiGet<Schemas['Media']>(`/api/v1/admin/media-items/${publicId.value}`)
    const first = media.value?.publicId !== loaded.publicId
    media.value = loaded
    if (first) fillForm(loaded)
  } catch (error) {
    message.value = problemText(error)
  }
}

watch(publicId, load, { immediate: true })

async function createChannel() {
  busy.value = true
  message.value = ''
  try {
    const channel = await apiPost<Schemas['Channel']>('/api/v1/admin/channels', {
      name: newChannel.name.trim(),
      handle: newChannel.handle.trim().replace(/^@/, '') || null,
    })
    await loadChannels()
    form.channelId = channel.id
    Object.assign(newChannel, { open: false, name: '', handle: '', original: false })
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

function addPerson(person: Schemas['PersonRef'], role: 'host' | 'guest') {
  if (!people.value.some((p) => p.publicId === person.publicId)) {
    people.value.push({ ...person, role })
  }
}

const peopleChanged = computed(
  () =>
    !media.value ||
    people.value.map((p) => `${p.publicId}:${p.role}`).join() !==
      media.value.people.map((p) => `${p.publicId}:${p.role}`).join(),
)

async function save() {
  if (!form.channelId || !form.publishedOn) {
    message.value = '채널과 게시일을 넣어 주세요.'
    return
  }
  busy.value = true
  message.value = ''
  notice.value = ''
  const values = {
    channelId: form.channelId,
    programId: form.programId,
    title: form.title.trim() || null,
    publishedOn: form.publishedOn,
    sponsored: form.sponsored,
    sponsorNote: form.sponsorNote.trim() || null,
  }
  try {
    let saved = media.value
      ? await apiWrite<Schemas['Media']>(
          'PATCH',
          `/api/v1/admin/media-items/${media.value.publicId}`,
          values,
          media.value.etag,
        )
      : await apiPost<Schemas['Media']>('/api/v1/admin/media-items', {
          url: form.url.trim(),
          ...values,
        })
    if (peopleChanged.value || !media.value) {
      saved = await apiWrite<Schemas['Media']>(
        'PUT',
        `/api/v1/admin/media-items/${saved.publicId}/people`,
        { people: people.value.map((p) => ({ personId: p.publicId, role: p.role })) },
        saved.etag,
      )
    }
    localStorage.setItem(
      LAST_INPUT_STORAGE_NAME,
      JSON.stringify({
        channelId: form.channelId,
        programId: form.programId,
        people: people.value,
      }),
    )
    media.value = saved
    fillForm(saved)
    notice.value = '저장했어요.'
    if (isNew.value) await navigateTo(`/admin/media/${saved.publicId}`, { replace: true })
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

async function linkPlace(placeId: string) {
  if (!media.value) return
  message.value = ''
  try {
    await apiWrite(
      'POST',
      `/api/v1/admin/media-items/${media.value.publicId}/visits`,
      { placeId },
      media.value.etag,
    )
  } catch (error) {
    message.value = problemText(error)
  }
  await load()
}

async function skipMedia() {
  if (!media.value) return
  busy.value = true
  message.value = ''
  try {
    media.value = await apiWrite<Schemas['Media']>(
      'POST',
      `/api/v1/admin/media-items/${media.value.publicId}:skip`,
      { reason: skip.reason, note: skip.note.trim() || null },
      media.value.etag,
    )
    skip.open = false
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

function onKeydown(event: KeyboardEvent) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 's') {
    event.preventDefault()
    if (editable.value || isNew.value) void save()
  }
}
onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <div class="adm-page">
    <div class="adm-head">
      <h1>{{ isNew ? '새 콘텐츠' : (media?.title ?? '근거 등록') }}</h1>
      <span v-if="media" class="adm-row">
        <span class="adm-badge">{{ label(adminLabels.media, media.status) }}</span>
        <span v-if="media.linkStatus !== 'ok'" class="adm-badge adm-badge-warn">
          {{ label(adminLabels.link, media.linkStatus) }}
        </span>
      </span>
    </div>
    <ProblemNotice v-if="message" :message="message" />

    <div class="adm-split">
      <div class="adm-form">
        <section class="adm-section">
          <h2><span class="adm-step">1</span> 링크</h2>
          <label class="adm-field">
            <span>영상 주소</span>
            <input
              v-model="form.url"
              class="adm-input"
              type="url"
              maxlength="500"
              required
              :readonly="!isNew"
            />
            <small v-if="isNew && form.url && !videoId">
              유튜브 영상 주소(watch·youtu.be·shorts·live)를 넣어 주세요.
            </small>
          </label>
        </section>

        <section class="adm-section">
          <h2><span class="adm-step">2</span> 영상 정보</h2>
          <fieldset class="adm-form plain" :disabled="!(editable || isNew) || busy">
            <label class="adm-field">
              <span>제목 <small>플레이어에서 보고 직접 적어요</small></span>
              <input v-model="form.title" class="adm-input" maxlength="300" />
            </label>
            <div class="adm-grid">
              <label class="adm-field">
                <span>채널</span>
                <select v-model="form.channelId" class="adm-input" required>
                  <option :value="null" disabled>고르세요</option>
                  <option v-for="channel in channels" :key="channel.id" :value="channel.id">
                    {{ channel.name }}{{ channel.handle ? ` (${channel.handle})` : '' }}
                  </option>
                </select>
              </label>
              <label class="adm-field">
                <span>프로그램 <small>선택</small></span>
                <select v-model="form.programId" class="adm-input">
                  <option :value="null">없음</option>
                  <option v-for="program in programs" :key="program.id" :value="program.id">
                    {{ program.name }}
                  </option>
                </select>
              </label>
              <label class="adm-field">
                <span>게시일</span>
                <input
                  v-model="form.publishedOn"
                  class="adm-input"
                  type="date"
                  :max="seoulToday()"
                  required
                />
              </label>
            </div>
            <p class="adm-hint">
              플레이어 아래 YouTube가 보여 주는 채널 이름이 고른 채널과 같은지, 원 채널인지
              확인해요.
            </p>
            <button
              v-if="!newChannel.open"
              type="button"
              class="adm-btn"
              @click="newChannel.open = true"
            >
              새 채널
            </button>
            <div v-else class="adm-form inset">
              <div class="adm-grid">
                <label class="adm-field">
                  <span>채널 이름</span>
                  <input v-model="newChannel.name" class="adm-input" maxlength="100" />
                </label>
                <label class="adm-field">
                  <span>핸들 <small>선택, @ 없이</small></span>
                  <input v-model="newChannel.handle" class="adm-input" maxlength="100" />
                </label>
              </div>
              <label class="adm-check">
                <input v-model="newChannel.original" type="checkbox" />
                출연자·제작자 본인이나 방송사·제작사 공식 채널(원 채널)이 맞아요
              </label>
              <div class="adm-row">
                <button
                  type="button"
                  class="adm-btn adm-btn-primary"
                  :disabled="!newChannel.name.trim() || !newChannel.original"
                  @click="createChannel"
                >
                  채널 만들기
                </button>
                <button type="button" class="adm-btn" @click="newChannel.open = false">취소</button>
              </div>
            </div>
          </fieldset>
        </section>

        <section class="adm-section">
          <h2><span class="adm-step">3</span> 출연자·광고</h2>
          <fieldset class="adm-form plain" :disabled="!(editable || isNew) || busy">
            <ul v-if="people.length" class="adm-chips">
              <li v-for="(person, index) in people" :key="person.publicId">
                {{ person.name }} · {{ person.role === 'host' ? '진행' : '게스트' }}
                <button
                  type="button"
                  :aria-label="`${person.name} 빼기`"
                  @click="people.splice(index, 1)"
                >
                  ×
                </button>
              </li>
            </ul>
            <p v-else class="adm-hint">출연자가 없어요.</p>
            <AdminPersonPicker
              label="출연자 더하기(게스트)"
              :exclude="people.map((p) => p.publicId)"
              @pick="addPerson($event, 'guest')"
            />
            <label class="adm-check">
              <input v-model="form.sponsored" type="checkbox" />
              영상에 광고·협찬 표시가 있어요
            </label>
            <label v-if="form.sponsored" class="adm-field">
              <span>광고 메모 <small>영상에 보이는 표시만 적어요</small></span>
              <input v-model="form.sponsorNote" class="adm-input" maxlength="200" />
            </label>
          </fieldset>
          <div v-if="editable || isNew" class="adm-row">
            <button
              type="button"
              class="adm-btn adm-btn-primary"
              :disabled="busy || (isNew && !videoId)"
              @click="save"
            >
              {{ isNew ? '콘텐츠 만들기' : '영상 정보 저장' }}
            </button>
            <span v-if="notice" class="adm-hint" role="status">{{ notice }}</span>
          </div>
        </section>

        <template v-if="media">
          <section class="adm-section">
            <h2><span class="adm-step">4</span> 가게와 근거</h2>
            <AdminVisitCard
              v-for="visit in media.visits"
              :key="visit.id"
              :visit="visit"
              :skip-reasons="skipReasons"
              :current-time="player.currentTime"
              @changed="load"
              @seek="player.seek"
            />
            <AdminPlacePicker v-if="editable" @pick="linkPlace" />
          </section>

          <section v-if="editable" class="adm-section">
            <h2>영상 전체 제외</h2>
            <p class="adm-hint">
              해외·이해관계·원 채널 아님처럼 영상 전체를 근거로 쓰지 않을 때만 써요. 원 채널이
              아니면 메모에 원 채널 영상 주소를 적어요.
            </p>
            <button v-if="!skip.open" type="button" class="adm-btn" @click="skip.open = true">
              영상 전체 제외
            </button>
            <form v-else class="adm-form" @submit.prevent="skipMedia">
              <label class="adm-field">
                <span>사유</span>
                <select v-model="skip.reason" class="adm-input" required>
                  <option value="" disabled>고르세요</option>
                  <option v-for="code in skipReasons" :key="code.code" :value="code.code">
                    {{ code.label }}
                  </option>
                </select>
              </label>
              <label class="adm-field">
                <span>메모</span>
                <input v-model="skip.note" class="adm-input" maxlength="300" />
              </label>
              <div class="adm-row">
                <button class="adm-btn adm-btn-danger" :disabled="busy">제외하기</button>
                <button type="button" class="adm-btn" @click="skip.open = false">취소</button>
              </div>
            </form>
          </section>
          <p v-else-if="media.status === 'skipped'" class="notice" role="status">
            제외한 영상이에요. 사유:
            {{ skipReasons.find((c) => c.code === media?.skipReason)?.label ?? media.skipReason }}
            <template v-if="media.skipNote"> · {{ media.skipNote }}</template>
          </p>
        </template>
      </div>

      <aside class="adm-sticky">
        <iframe
          v-if="playerSrc"
          ref="frame"
          :key="playerSrc"
          class="adm-player"
          :src="playerSrc"
          title="영상 플레이어"
          allow="encrypted-media; picture-in-picture; fullscreen"
          referrerpolicy="strict-origin-when-cross-origin"
        />
        <p v-else class="adm-empty">영상 주소를 넣으면 여기서 볼 수 있어요.</p>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.plain {
  min-width: 0;
  margin: 0;
  padding: 0;
  border: 0;
}

.inset {
  padding: 12px;
  border: 1px dashed var(--c-line);
  border-radius: var(--radius);
}
</style>
