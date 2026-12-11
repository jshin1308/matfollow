<script setup lang="ts">
// ADM-20·21 문의 상세(FR-ADMIN-20~22). 이메일은 가려 보이고, 원문 보기·내보내기는 사유와 함께 활동 기록에 남는다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })

const route = useRoute()
const can = useCan()
const types = useCodes('inquiry_type')
const id = computed(() => String(route.params.id))
useHead({ title: () => `문의 ${id.value} | ${loginMessages.productName}` })

const inquiry = ref<Schemas['Inquiry'] | null>(null)
const form = reactive({ status: 'new', adminMemo: '' })
const reply = ref('')
const reason = ref('')
const revealed = ref<string | null>(null)
const busy = ref(false)
const message = ref('')
const notice = ref('')

function fill(value: Schemas['Inquiry']) {
  inquiry.value = value
  form.status = value.status
  form.adminMemo = value.adminMemo ?? ''
}

async function load() {
  try {
    fill(await apiGet<Schemas['Inquiry']>(`/api/v1/admin/inquiries/${id.value}`))
  } catch (error) {
    message.value = problemText(error)
  }
}
watch(id, load, { immediate: true })

async function run(task: () => Promise<void>, done: string) {
  busy.value = true
  message.value = ''
  notice.value = ''
  try {
    await task()
    notice.value = done
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

const save = () =>
  run(async () => {
    fill(
      await apiWrite<Schemas['Inquiry']>(
        'PATCH',
        `/api/v1/admin/inquiries/${id.value}`,
        { status: form.status, adminMemo: form.adminMemo.trim() || null },
        inquiry.value?.etag,
      ),
    )
  }, '저장했어요.')

const sendReply = () =>
  run(async () => {
    await apiPost(`/api/v1/admin/inquiries/${id.value}:reply`, { body: reply.value.trim() })
    reply.value = ''
  }, '회신 메일을 발송함에 넣었어요.')

const reveal = () =>
  run(async () => {
    revealed.value = (
      await apiPost<Schemas['RevealedEmail']>(`/api/v1/admin/inquiries/${id.value}:reveal-email`, {
        reason: reason.value.trim(),
      })
    ).replyEmail
  }, '원문을 보였어요. 조회가 활동 기록에 남았어요.')

/** 열람 요청 회신용 내보내기(JSON 파일). */
const exportData = () =>
  run(async () => {
    const data = await apiPost<Schemas['InquiryExport']>(
      `/api/v1/admin/inquiries/${id.value}:export`,
      { reason: reason.value.trim() },
    )
    const url = URL.createObjectURL(
      new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }),
    )
    const link = document.createElement('a')
    link.href = url
    link.download = `inquiry-${id.value}-export.json`
    link.click()
    URL.revokeObjectURL(url)
  }, '내보냈어요. 내보내기가 활동 기록에 남았어요.')

const toIntake = () =>
  run(async () => {
    await apiPost(`/api/v1/admin/inquiries/${id.value}:to-intake`)
  }, '입력 대기열에 넣었어요.')
</script>

<template>
  <div class="adm-page">
    <NuxtLink to="/admin/inquiries" class="adm-hint">← 문의 목록</NuxtLink>
    <ProblemNotice v-if="message" :message="message" />
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <template v-if="inquiry">
      <h1>
        문의 {{ inquiry.id }} ·
        {{ types.find((t) => t.code === inquiry?.typeCode)?.label ?? inquiry.typeCode }}
      </h1>
      <dl class="adm-dl">
        <dt>상태</dt>
        <dd>{{ label(adminLabels.inquiry, inquiry.status) }}</dd>
        <dt>보낸 사람</dt>
        <dd>{{ label(adminLabels.requester, inquiry.requesterType) }}</dd>
        <dt>받은 때</dt>
        <dd>{{ shortDateTime(inquiry.createdAt) }}</dd>
        <dt>처리 기한</dt>
        <dd>{{ inquiry.dueOn ?? '없음' }}</dd>
        <template v-if="inquiry.privacyKind">
          <dt>개인정보 요청</dt>
          <dd>
            {{ label(adminLabels.privacy, inquiry.privacyKind) }} ·
            {{
              inquiry.verifiedAt ? `본인 확인 ${shortDateTime(inquiry.verifiedAt)}` : '본인 확인 전'
            }}
          </dd>
        </template>
        <template v-if="inquiry.place">
          <dt>가게</dt>
          <dd>
            <NuxtLink :to="`/admin/places/${inquiry.place.publicId}`">{{
              inquiry.place.name
            }}</NuxtLink>
          </dd>
        </template>
        <template v-if="inquiry.linkUrl">
          <dt>링크</dt>
          <dd>
            <a :href="inquiry.linkUrl" target="_blank" rel="noopener noreferrer">{{
              inquiry.linkUrl
            }}</a>
          </dd>
        </template>
        <dt>회신 이메일</dt>
        <dd>{{ revealed ?? inquiry.replyEmail ?? '없음' }}</dd>
      </dl>
      <section class="adm-section">
        <h2>내용</h2>
        <p class="body">{{ inquiry.body }}</p>
      </section>

      <form v-if="can('inquiry.handle')" class="adm-section" @submit.prevent="save">
        <h2>처리</h2>
        <label class="adm-field">
          <span>상태</span>
          <select v-model="form.status" class="adm-input">
            <option v-for="(name, code) in adminLabels.inquiry" :key="code" :value="code">
              {{ name }}
            </option>
          </select>
        </label>
        <label class="adm-field">
          <span>관리자 메모 <small>요청자에게 보이지 않아요</small></span>
          <textarea v-model="form.adminMemo" class="adm-input" maxlength="500" />
        </label>
        <div class="adm-row">
          <button class="adm-btn adm-btn-primary" :disabled="busy">저장</button>
          <button
            v-if="inquiry.linkUrl && can('intake.create')"
            type="button"
            class="adm-btn"
            :disabled="busy"
            @click="toIntake"
          >
            입력 대기열에 넣기
          </button>
        </div>
      </form>

      <form
        v-if="can('inquiry.reply') && inquiry.replyEmail"
        class="adm-section"
        @submit.prevent="sendReply"
      >
        <h2>회신 메일</h2>
        <label class="adm-field">
          <span>본문</span>
          <textarea v-model="reply" class="adm-input" maxlength="2000" required />
        </label>
        <div class="adm-row">
          <button class="adm-btn adm-btn-primary" :disabled="busy">회신 보내기</button>
        </div>
      </form>

      <section
        v-if="inquiry.replyEmail && (can('privacy.read') || can('privacy.export'))"
        class="adm-section"
      >
        <h2>개인정보 보기·내보내기</h2>
        <label class="adm-field">
          <span>사유 <small>활동 기록에 남아요</small></span>
          <input v-model="reason" class="adm-input" maxlength="200" />
        </label>
        <div class="adm-row">
          <button
            v-if="can('privacy.read')"
            type="button"
            class="adm-btn"
            :disabled="busy || !reason.trim()"
            @click="reveal"
          >
            이메일 원문 보기
          </button>
          <button
            v-if="can('privacy.export') && inquiry.privacyKind"
            type="button"
            class="adm-btn"
            :disabled="busy || !reason.trim()"
            @click="exportData"
          >
            내 정보 내보내기(JSON)
          </button>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.body {
  white-space: pre-wrap;
}
</style>
