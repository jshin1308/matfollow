<script setup lang="ts">
// ADM-41 메일 발송(FR-ADMIN-24). 실패한 메일은 다시 보내기로 발송 차례에 넣는다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `메일 발송 | ${loginMessages.productName}` })

const route = useRoute()
const can = useCan()
const status = computed(() => String(route.query.status ?? ''))
const list = useAdminList<Schemas['Mail']>(
  () => `/api/v1/admin/mail-outbox${query({ status: status.value, pageSize: 30 })}`,
)
const message = ref('')

async function retry(mail: Schemas['Mail']) {
  message.value = ''
  try {
    await apiPost(`/api/v1/admin/mail-outbox/${mail.id}:retry`)
  } catch (error) {
    message.value = problemText(error)
  }
  await list.reload()
}
</script>

<template>
  <div class="adm-page">
    <h1>메일 발송</h1>
    <nav class="adm-tabs" aria-label="상태">
      <NuxtLink
        v-for="tab in ['', 'queued', 'sent', 'failed']"
        :key="tab"
        :to="{ query: { status: tab || undefined } }"
        :aria-current="status === tab ? 'page' : undefined"
      >
        {{ tab ? label(adminLabels.mail, tab) : '전체' }}
      </NuxtLink>
    </nav>
    <ProblemNotice v-if="message || list.error.value" :message="message || list.error.value" />
    <div class="adm-table-wrap">
      <table class="adm-table">
        <thead>
          <tr>
            <th>템플릿</th>
            <th>받는 사람</th>
            <th>상태</th>
            <th class="num">시도</th>
            <th>만든 때</th>
            <th />
          </tr>
        </thead>
        <tbody>
          <tr v-for="mail in list.items.value" :key="mail.id">
            <td>{{ mail.template }}</td>
            <td>{{ mail.toEmail }}</td>
            <td>
              <span class="adm-badge" :class="{ 'adm-badge-warn': mail.status === 'failed' }">
                {{ label(adminLabels.mail, mail.status) }}
              </span>
              <span v-if="mail.lastError" class="adm-hint adm-clip">{{ mail.lastError }}</span>
            </td>
            <td class="num">{{ mail.attempts }}</td>
            <td>{{ shortDateTime(mail.createdAt) }}</td>
            <td>
              <button
                v-if="mail.status === 'failed' && can('mail.retry')"
                type="button"
                class="adm-btn"
                @click="retry(mail)"
              >
                다시 보내기
              </button>
            </td>
          </tr>
          <tr v-if="!list.loading.value && list.items.value.length === 0">
            <td colspan="6" class="adm-empty">메일이 없어요.</td>
          </tr>
        </tbody>
      </table>
    </div>
    <button v-if="list.hasMore.value" type="button" class="adm-btn" @click="list.more">
      더 보기
    </button>
  </div>
</template>
