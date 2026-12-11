<script setup lang="ts">
// ADM-14 출연자·채널·프로그램(FR-ADMIN-16). 탭은 주소(?tab=)에 남는다. 고치기·지우기는 If-Match로 보낸다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `출연자·채널 | ${loginMessages.productName}` })

const TABS = { people: '출연자', channels: '채널', programs: '프로그램' } as const
type Tab = keyof typeof TABS

const route = useRoute()
const can = useCan()
const tab = computed<Tab>(() => {
  const value = String(route.query.tab ?? 'people')
  return value in TABS ? (value as Tab) : 'people'
})
const message = ref('')
const busy = ref(false)

async function run(task: () => Promise<unknown>, after: () => unknown) {
  busy.value = true
  message.value = ''
  try {
    await task()
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
    await after()
  }
}

// 출연자
const personQuery = ref('')
const people = useAdminList<Schemas['Person']>(() =>
  tab.value === 'people'
    ? `/api/v1/admin/people${query({ q: String(route.query.q ?? ''), pageSize: 30 })}`
    : '',
)
const newPerson = ref('')
const editing = ref<string | number | null>(null)
const editName = ref('')

const addPerson = () =>
  run(
    () => apiPost('/api/v1/admin/people', { name: newPerson.value.trim() }),
    () => ((newPerson.value = ''), people.reload()),
  )
const renamePerson = (person: Schemas['Person']) =>
  run(
    () =>
      apiWrite(
        'PATCH',
        `/api/v1/admin/people/${person.publicId}`,
        { name: editName.value.trim() },
        person.etag,
      ),
    () => ((editing.value = null), people.reload()),
  )
const deletePerson = (person: Schemas['Person']) =>
  run(
    () => apiWrite('DELETE', `/api/v1/admin/people/${person.publicId}`, undefined, person.etag),
    people.reload,
  )

// 채널
const channels = useAdminList<Schemas['Channel']>(() =>
  tab.value === 'people' ? '' : '/api/v1/admin/channels?pageSize=100',
)
const channelForm = reactive({
  name: '',
  handle: '',
  externalId: '',
  owner: null as Schemas['PersonRef'] | null,
})

function editChannel(channel: Schemas['Channel']) {
  editing.value = channel.id
  Object.assign(channelForm, {
    name: channel.name,
    handle: channel.handle ?? '',
    externalId: channel.externalId ?? '',
    owner: channel.owner ?? null,
  })
}

function resetChannelForm() {
  editing.value = null
  Object.assign(channelForm, { name: '', handle: '', externalId: '', owner: null })
}

function channelBody() {
  return {
    name: channelForm.name.trim(),
    handle: channelForm.handle.trim().replace(/^@/, '') || null,
    externalId: channelForm.externalId.trim() || null,
    ownerPersonId: channelForm.owner?.publicId ?? null,
  }
}

const saveChannel = (channel?: Schemas['Channel']) =>
  run(
    () =>
      channel
        ? apiWrite('PATCH', `/api/v1/admin/channels/${channel.id}`, channelBody(), channel.etag)
        : apiPost('/api/v1/admin/channels', channelBody()),
    () => (resetChannelForm(), channels.reload()),
  )
const deleteChannel = (channel: Schemas['Channel']) =>
  run(
    () => apiWrite('DELETE', `/api/v1/admin/channels/${channel.id}`, undefined, channel.etag),
    channels.reload,
  )

// 프로그램
const programChannel = ref<number | null>(null)
const programs = ref<Schemas['Program'][]>([])
const newProgram = ref('')

async function loadPrograms() {
  programs.value = programChannel.value
    ? (
        await apiGet<Schemas['ProgramList']>(
          `/api/v1/admin/programs${query({ channelId: programChannel.value })}`,
        )
      ).items
    : []
}
watch(programChannel, loadPrograms)

const addProgram = () =>
  run(
    () =>
      apiPost('/api/v1/admin/programs', {
        channelId: programChannel.value,
        name: newProgram.value.trim(),
      }),
    () => ((newProgram.value = ''), loadPrograms()),
  )
const renameProgram = (program: Schemas['Program']) =>
  run(
    () =>
      apiWrite(
        'PATCH',
        `/api/v1/admin/programs/${program.id}`,
        { name: editName.value.trim() },
        program.etag,
      ),
    () => ((editing.value = null), loadPrograms()),
  )
const setHosts = (program: Schemas['Program'], ids: string[]) =>
  run(
    () =>
      apiWrite(
        'PUT',
        `/api/v1/admin/programs/${program.id}/hosts`,
        { personIds: ids },
        program.etag,
      ),
    loadPrograms,
  )
const deleteProgram = (program: Schemas['Program']) =>
  run(
    () => apiWrite('DELETE', `/api/v1/admin/programs/${program.id}`, undefined, program.etag),
    loadPrograms,
  )

watch(tab, () => {
  editing.value = null
  message.value = ''
})
</script>

<template>
  <div class="adm-page">
    <h1>출연자·채널·프로그램</h1>
    <nav class="adm-tabs" aria-label="종류">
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

    <template v-if="tab === 'people'">
      <form
        class="adm-row"
        role="search"
        @submit.prevent="navigateTo({ query: { tab, q: personQuery.trim() || undefined } })"
      >
        <input
          v-model="personQuery"
          class="adm-input adm-grow"
          type="search"
          placeholder="이름"
          aria-label="출연자 검색"
        />
        <button class="adm-btn">찾기</button>
      </form>
      <form v-if="can('person.edit')" class="adm-row" @submit.prevent="addPerson">
        <input
          v-model="newPerson"
          class="adm-input adm-grow"
          maxlength="50"
          required
          placeholder="새 출연자 이름"
          aria-label="새 출연자 이름"
        />
        <button class="adm-btn adm-btn-primary" :disabled="busy">출연자 만들기</button>
      </form>
      <div class="adm-table-wrap">
        <table class="adm-table">
          <thead>
            <tr>
              <th>이름</th>
              <th>주소 이름</th>
              <th class="num">공개 가게</th>
              <th />
            </tr>
          </thead>
          <tbody>
            <tr v-for="person in people.items.value" :key="person.publicId">
              <td>
                <form
                  v-if="editing === person.publicId"
                  class="adm-row"
                  @submit.prevent="renamePerson(person)"
                >
                  <input
                    v-model="editName"
                    class="adm-input"
                    maxlength="50"
                    required
                    aria-label="이름"
                  />
                  <button class="adm-btn adm-btn-primary" :disabled="busy">저장</button>
                  <button type="button" class="adm-btn" @click="editing = null">취소</button>
                </form>
                <template v-else>{{ person.name }}</template>
              </td>
              <td>{{ person.slug }}</td>
              <td class="num">{{ person.publishedPlaces }}</td>
              <td>
                <div v-if="can('person.edit') && editing !== person.publicId" class="adm-row">
                  <button
                    type="button"
                    class="adm-btn"
                    @click="((editing = person.publicId), (editName = person.name))"
                  >
                    이름 바꾸기
                  </button>
                  <button
                    type="button"
                    class="adm-btn adm-btn-danger"
                    :disabled="busy"
                    @click="deletePerson(person)"
                  >
                    지우기
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="!people.loading.value && people.items.value.length === 0">
              <td colspan="4" class="adm-empty">출연자가 없어요.</td>
            </tr>
          </tbody>
        </table>
      </div>
      <button v-if="people.hasMore.value" type="button" class="adm-btn" @click="people.more">
        더 보기
      </button>
    </template>

    <template v-else-if="tab === 'channels'">
      <form
        v-if="can('person.edit')"
        class="adm-section"
        @submit.prevent="saveChannel(channels.items.value.find((c) => c.id === editing))"
      >
        <h2>{{ editing ? '채널 고치기' : '새 채널' }}</h2>
        <div class="adm-grid">
          <label class="adm-field"
            ><span>이름</span
            ><input v-model="channelForm.name" class="adm-input" maxlength="100" required
          /></label>
          <label class="adm-field"
            ><span>핸들 <small>@ 없이</small></span
            ><input v-model="channelForm.handle" class="adm-input" maxlength="100"
          /></label>
          <label class="adm-field"
            ><span>채널 ID <small>UC로 시작</small></span
            ><input v-model="channelForm.externalId" class="adm-input" maxlength="40"
          /></label>
        </div>
        <p class="adm-hint">
          대표 출연자: {{ channelForm.owner?.name ?? '없음' }}
          <button
            v-if="channelForm.owner"
            type="button"
            class="adm-link"
            @click="channelForm.owner = null"
          >
            빼기
          </button>
        </p>
        <AdminPersonPicker label="대표 출연자(본인 채널이면)" @pick="channelForm.owner = $event" />
        <div class="adm-row">
          <button class="adm-btn adm-btn-primary" :disabled="busy">
            {{ editing ? '저장' : '채널 만들기' }}
          </button>
          <button v-if="editing" type="button" class="adm-btn" @click="resetChannelForm">
            취소
          </button>
        </div>
      </form>
      <div class="adm-table-wrap">
        <table class="adm-table">
          <thead>
            <tr>
              <th>이름</th>
              <th>핸들·채널 ID</th>
              <th>대표 출연자</th>
              <th />
            </tr>
          </thead>
          <tbody>
            <tr v-for="channel in channels.items.value" :key="channel.id">
              <td>{{ channel.name }}</td>
              <td>
                {{ channel.handle ? `@${channel.handle}` : '' }}
                <span class="adm-hint">{{ channel.externalId }}</span>
              </td>
              <td>{{ channel.owner?.name }}</td>
              <td>
                <div v-if="can('person.edit')" class="adm-row">
                  <button type="button" class="adm-btn" @click="editChannel(channel)">
                    고치기
                  </button>
                  <button
                    type="button"
                    class="adm-btn adm-btn-danger"
                    :disabled="busy"
                    @click="deleteChannel(channel)"
                  >
                    지우기
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="!channels.loading.value && channels.items.value.length === 0">
              <td colspan="4" class="adm-empty">채널이 없어요.</td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>

    <template v-else>
      <label class="adm-field">
        <span>채널</span>
        <select v-model="programChannel" class="adm-input">
          <option :value="null" disabled>채널을 고르세요</option>
          <option v-for="channel in channels.items.value" :key="channel.id" :value="channel.id">
            {{ channel.name }}
          </option>
        </select>
      </label>
      <template v-if="programChannel">
        <form v-if="can('person.edit')" class="adm-row" @submit.prevent="addProgram">
          <input
            v-model="newProgram"
            class="adm-input adm-grow"
            maxlength="100"
            required
            placeholder="새 프로그램 이름"
            aria-label="새 프로그램 이름"
          />
          <button class="adm-btn adm-btn-primary" :disabled="busy">프로그램 만들기</button>
        </form>
        <article v-for="program in programs" :key="program.id" class="adm-section">
          <div class="adm-head">
            <form
              v-if="editing === program.id"
              class="adm-row"
              @submit.prevent="renameProgram(program)"
            >
              <input
                v-model="editName"
                class="adm-input"
                maxlength="100"
                required
                aria-label="프로그램 이름"
              />
              <button class="adm-btn adm-btn-primary" :disabled="busy">저장</button>
              <button type="button" class="adm-btn" @click="editing = null">취소</button>
            </form>
            <h2 v-else>{{ program.name }}</h2>
            <div v-if="can('person.edit') && editing !== program.id" class="adm-row">
              <button
                type="button"
                class="adm-btn"
                @click="((editing = program.id), (editName = program.name))"
              >
                이름 바꾸기
              </button>
              <button
                type="button"
                class="adm-btn adm-btn-danger"
                :disabled="busy"
                @click="deleteProgram(program)"
              >
                지우기
              </button>
            </div>
          </div>
          <ul v-if="program.hosts.length" class="adm-chips" aria-label="고정 출연자">
            <li v-for="host in program.hosts" :key="host.publicId">
              {{ host.name }}
              <button
                v-if="can('person.edit')"
                type="button"
                :aria-label="`${host.name} 빼기`"
                @click="
                  setHosts(
                    program,
                    program.hosts
                      .filter((h) => h.publicId !== host.publicId)
                      .map((h) => h.publicId),
                  )
                "
              >
                ×
              </button>
            </li>
          </ul>
          <AdminPersonPicker
            v-if="can('person.edit')"
            label="고정 출연자 더하기"
            :exclude="program.hosts.map((h) => h.publicId)"
            @pick="setHosts(program, [...program.hosts.map((h) => h.publicId), $event.publicId])"
          />
        </article>
        <p v-if="programs.length === 0" class="adm-empty">이 채널의 프로그램이 없어요.</p>
      </template>
    </template>
  </div>
</template>
