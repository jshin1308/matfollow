<script setup lang="ts">
// 가게 노출 조치(FR-ADMIN-12, POL-PRIV-07). 숨김은 90일까지이고, 기간 없는 숨김은 개인정보·안전·법적 요청·근거 소멸 사유만 된다.
// 규칙은 서버가 다시 확인하고, 화면은 고를 수 있는 값만 줄여 보여 준다.
import type { Schemas } from '~/utils/adminText'

const props = defineProps<{ publicId: string }>()

const INDEFINITE_HIDE = ['privacy', 'safety', 'legal', 'evidence_gone']
const MAX_HIDE_DAYS = 90

const can = useCan()
const items = ref<Schemas['Restriction'][]>([])
const reasons = ref<Schemas['RestrictionReason'][]>([])
const form = reactive({ kind: 'hidden', reasonCode: '', until: '' })
const busy = ref(false)
const message = ref('')

const needsEnd = computed(
  () => form.kind === 'hidden' && !INDEFINITE_HIDE.includes(form.reasonCode),
)
const maxUntil = computed(() => (form.kind === 'hidden' ? addDays(MAX_HIDE_DAYS) : undefined))

function addDays(days: number): string {
  const date = new Date(`${seoulToday()}T00:00:00+09:00`)
  date.setUTCDate(date.getUTCDate() + days)
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(date)
}

async function load() {
  try {
    const list = await apiGet<Schemas['RestrictionList']>(
      `/api/v1/admin/places/${props.publicId}/restrictions`,
    )
    items.value = list.items
    reasons.value = list.reasons
  } catch (error) {
    message.value = problemText(error)
  }
}

async function apply() {
  busy.value = true
  message.value = ''
  try {
    await apiPost(`/api/v1/admin/places/${props.publicId}/restrictions`, {
      kind: form.kind,
      reasonCode: form.reasonCode,
      // 고른 날 0시(서울)부터 다시 보인다.
      endsAt: form.until ? new Date(`${form.until}T00:00:00+09:00`).toISOString() : null,
    })
    Object.assign(form, { reasonCode: '', until: '' })
    await load()
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

async function end(item: Schemas['Restriction']) {
  busy.value = true
  message.value = ''
  try {
    await apiPost(`/api/v1/admin/place-restrictions/${item.id}:end`)
    await load()
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
}

function reasonLabel(code: string): string {
  return reasons.value.find((reason) => reason.code === code)?.label ?? code
}

onMounted(load)
</script>

<template>
  <div class="adm-form">
    <ProblemNotice v-if="message" :message="message" />
    <form v-if="can('restriction.apply')" class="adm-row" @submit.prevent="apply">
      <label class="adm-field">
        <span>조치</span>
        <select v-model="form.kind" class="adm-input">
          <option value="hidden">숨김</option>
          <option value="ranking_excluded">순위 제외</option>
        </select>
      </label>
      <label class="adm-field">
        <span>사유</span>
        <select v-model="form.reasonCode" class="adm-input" required>
          <option value="" disabled>고르기</option>
          <option v-for="reason in reasons" :key="reason.code" :value="reason.code">
            {{ reason.label }}
          </option>
        </select>
      </label>
      <label class="adm-field">
        <span>다시 보이는 날 <small v-if="!needsEnd">비우면 기간 없음</small></span>
        <input
          v-model="form.until"
          class="adm-input"
          type="date"
          :min="addDays(1)"
          :max="maxUntil"
          :required="needsEnd"
        />
      </label>
      <button class="adm-btn adm-btn-primary adm-end" :disabled="busy">조치 걸기</button>
    </form>
    <p class="adm-hint">
      숨기면 공개 화면과 검색에서 바로 빠져요. 숨김은 {{ MAX_HIDE_DAYS }}일까지 걸 수 있고,
      사생활·신변 안전·법적 요청·근거 소멸 사유만 기간 없이 숨길 수 있어요.
    </p>
    <div class="adm-table-wrap">
      <table class="adm-table">
        <thead>
          <tr>
            <th>조치</th>
            <th>사유</th>
            <th>시작</th>
            <th>끝</th>
            <th />
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id">
            <td>
              <span class="adm-badge" :class="{ 'adm-badge-warn': item.active }">
                {{ label(adminLabels.restriction, item.kind) }}
              </span>
              <span v-if="!item.active" class="adm-hint">끝남·예정</span>
            </td>
            <td>{{ reasonLabel(item.reasonCode) }}</td>
            <td>{{ shortDateTime(item.startsAt) }}</td>
            <td>{{ item.endsAt ? shortDateTime(item.endsAt) : '기간 없음' }}</td>
            <td>
              <button
                v-if="
                  can('restriction.apply') && (!item.endsAt || new Date(item.endsAt) > new Date())
                "
                type="button"
                class="adm-btn"
                :disabled="busy"
                @click="end(item)"
              >
                지금 끝내기
              </button>
            </td>
          </tr>
          <tr v-if="items.length === 0">
            <td colspan="5" class="adm-empty">걸린 조치가 없어요.</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
