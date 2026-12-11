<script setup lang="ts">
// ADM-10 입력 대기열(FR-ADMIN-04~05). 휴대폰 맞춤 화면이다. 상태 탭은 주소(?status=)에 남는다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `입력 대기열 | ${loginMessages.productName}` })

type Item = Schemas['IntakeItem']
const TABS = ['waiting', 'in_progress', 'published', 'skipped'] as const

const route = useRoute()
const can = useCan()
const { me } = useAdminMe()
const skipReasons = useCodes('skip_reason')

const status = computed(() => {
  const value = String(route.query.status ?? 'waiting')
  return (TABS as readonly string[]).includes(value) ? value : 'waiting'
})
const list = useAdminList<Item>(
  () => `/api/v1/admin/intake-items${query({ status: status.value, pageSize: 50 })}`,
)

const url = ref(typeof route.query.url === 'string' ? route.query.url : '')
const adding = ref(false)
const message = ref('')
const notice = ref('')
const skipping = ref<number | null>(null)
const skipReason = ref('')
const busy = ref<number | null>(null)

async function add() {
  if (!url.value.trim()) return
  adding.value = true
  message.value = ''
  notice.value = ''
  try {
    await apiPost('/api/v1/admin/intake-items', { url: url.value.trim() })
    url.value = ''
    notice.value = '대기열에 넣었어요.'
    await list.reload()
  } catch (error) {
    message.value = problemText(error)
  } finally {
    adding.value = false
  }
}

/** 꺼내기: 입력 중으로 잡고 근거 등록(ADM-11)을 연다. 이미 콘텐츠가 있으면 그 콘텐츠를 연다. */
async function claim(item: Item) {
  busy.value = item.id
  message.value = ''
  try {
    const claimed = await apiPost<Item>(`/api/v1/admin/intake-items/${item.id}:claim`)
    await navigateTo(
      claimed.mediaPublicId
        ? `/admin/media/${claimed.mediaPublicId}`
        : { path: '/admin/media/new', query: { url: claimed.url } },
    )
  } catch (error) {
    message.value = problemText(error)
    await list.reload()
  } finally {
    busy.value = null
  }
}

async function act(item: Item, action: 'release' | 'skip') {
  busy.value = item.id
  message.value = ''
  try {
    await apiPost(
      `/api/v1/admin/intake-items/${item.id}:${action}`,
      action === 'skip' ? { reason: skipReason.value } : undefined,
    )
    skipping.value = null
    skipReason.value = ''
    await list.reload()
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = null
  }
}

function claimedByOther(item: Item): boolean {
  return !!item.claimedBy && item.claimedBy.publicId !== me.value?.publicId
}
</script>

<template>
  <div class="adm-page">
    <h1>입력 대기열</h1>

    <form v-if="can('intake.create')" class="adm-row" @submit.prevent="add">
      <label class="adm-grow adm-field">
        <span class="sr-only">영상 주소</span>
        <input
          v-model="url"
          class="adm-input"
          type="url"
          inputmode="url"
          maxlength="500"
          placeholder="영상 주소 붙여넣기"
          required
        />
      </label>
      <button class="adm-btn adm-btn-primary" :disabled="adding">넣기</button>
    </form>
    <ProblemNotice v-if="message" :message="message" />
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <nav class="adm-tabs" aria-label="상태">
      <NuxtLink
        v-for="tab in TABS"
        :key="tab"
        :to="{ query: { status: tab } }"
        :aria-current="status === tab ? 'page' : undefined"
      >
        {{ adminLabels.intake[tab] }}
      </NuxtLink>
    </nav>

    <ProblemNotice v-if="list.error.value" :message="list.error.value" />
    <ul class="intake-list">
      <li v-for="item in list.items.value" :key="item.id" class="intake-item">
        <div class="intake-main">
          <a :href="item.url" target="_blank" rel="noopener noreferrer" class="adm-clip">
            {{ item.url.replace(/^https?:\/\/(www\.)?/, '') }}
          </a>
          <span class="adm-hint">
            {{ shortDateTime(item.createdAt) }}
            <span v-if="item.source === 'member'" class="adm-badge adm-badge-on">제보</span>
            <template v-if="item.claimedBy">
              · {{ item.claimedBy.nickname ?? '다른 운영자' }}님 입력 중</template
            >
          </span>
        </div>
        <div v-if="can('media.edit')" class="adm-row">
          <template v-if="item.status === 'waiting' || item.status === 'in_progress'">
            <button
              v-if="!claimedByOther(item)"
              type="button"
              class="adm-btn adm-btn-primary"
              :disabled="busy === item.id"
              @click="claim(item)"
            >
              {{ item.claimedBy ? '이어서 입력' : '꺼내기' }}
            </button>
            <button
              v-if="item.claimedBy && !claimedByOther(item)"
              type="button"
              class="adm-btn"
              :disabled="busy === item.id"
              @click="act(item, 'release')"
            >
              내려놓기
            </button>
            <button
              v-if="skipping !== item.id"
              type="button"
              class="adm-btn"
              @click="((skipping = item.id), (skipReason = ''))"
            >
              제외
            </button>
          </template>
          <NuxtLink
            v-else-if="item.mediaPublicId"
            class="adm-btn"
            :to="`/admin/media/${item.mediaPublicId}`"
          >
            콘텐츠 보기
          </NuxtLink>
        </div>
        <form v-if="skipping === item.id" class="adm-row" @submit.prevent="act(item, 'skip')">
          <label class="adm-grow adm-field">
            <span>제외 사유</span>
            <select v-model="skipReason" class="adm-input" required>
              <option value="" disabled>고르세요</option>
              <option v-for="code in skipReasons" :key="code.code" :value="code.code">
                {{ code.label }}
              </option>
            </select>
          </label>
          <button class="adm-btn adm-btn-danger" :disabled="busy === item.id">제외하기</button>
          <button type="button" class="adm-btn" @click="skipping = null">취소</button>
        </form>
      </li>
      <li v-if="!list.loading.value && list.items.value.length === 0" class="adm-empty">
        {{
          status === 'waiting'
            ? '기다리는 영상이 없어요. 위 칸에 영상 주소를 넣어 보세요.'
            : '항목이 없어요.'
        }}
      </li>
    </ul>
    <button v-if="list.hasMore.value" type="button" class="adm-btn" @click="list.more">
      더 보기
    </button>
  </div>
</template>

<style scoped>
.intake-list {
  display: grid;
  margin: 0;
  padding: 0;
  list-style: none;
  border: 1px solid var(--c-line);
  border-radius: var(--radius);
}

.intake-item {
  display: grid;
  gap: 8px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--c-line);
}

.intake-item:last-child {
  border-bottom: 0;
}

.intake-main {
  display: grid;
  gap: 2px;
  min-width: 0;
}
</style>
