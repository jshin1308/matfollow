<script setup lang="ts">
// ADM-42 정기 작업(FR-ADMIN-20, FR-DATA-02). 최근 실행 기록과 실패 사유를 보고, 인허가 동기화는 지금 돌릴 수 있다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `정기 작업 | ${loginMessages.productName}` })

const can = useCan()
const runs = ref<Schemas['JobRun'][]>([])
const loading = ref(true)
const busy = ref(false)
const message = ref('')
const notice = ref('')

async function load() {
  loading.value = true
  try {
    runs.value = (await apiGet<Schemas['JobRunList']>('/api/v1/admin/sync-runs')).items
  } catch (error) {
    message.value = problemText(error)
  } finally {
    loading.value = false
  }
}

async function runLicense() {
  busy.value = true
  message.value = ''
  notice.value = ''
  try {
    await apiPost('/api/v1/admin/jobs/license:run')
    notice.value = '인허가 동기화를 시작했어요. 끝나면 아래 기록에 결과가 나와요.'
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = false
  }
  await load()
}

function counts(run: Schemas['JobRun']): string {
  if (run.insertedCount === null) return ''
  return `새로 ${run.insertedCount} · 고침 ${run.updatedCount ?? 0} · 폐업 ${run.closedCount ?? 0}`
}

onMounted(load)
</script>

<template>
  <div class="adm-page">
    <div class="adm-head">
      <h1>정기 작업</h1>
      <div class="adm-row">
        <button type="button" class="adm-btn" :disabled="loading" @click="load">새로 고침</button>
        <button
          v-if="can('job.run')"
          type="button"
          class="adm-btn adm-btn-primary"
          :disabled="busy"
          @click="runLicense"
        >
          인허가 동기화 지금 돌리기
        </button>
      </div>
    </div>
    <p class="adm-hint">
      인허가 동기화는 매일 새벽 5시 10분에 돌아요. 실패하면 운영 알림 메일로 알려 드려요.
    </p>
    <ProblemNotice v-if="message" :message="message" />
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <div class="adm-table-wrap">
      <table class="adm-table">
        <thead>
          <tr>
            <th>작업</th>
            <th>상태</th>
            <th>시작</th>
            <th>끝</th>
            <th>결과</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="run in runs" :key="run.id">
            <td>{{ label(adminLabels.job, run.job) }}</td>
            <td>
              <span class="adm-badge" :class="{ 'adm-badge-warn': run.status === 'failed' }">
                {{ label(adminLabels.jobStatus, run.status) }}
              </span>
            </td>
            <td>{{ shortDateTime(run.startedAt) }}</td>
            <td>{{ shortDateTime(run.finishedAt) }}</td>
            <td>
              {{ counts(run) }}
              <span v-if="run.error" class="adm-hint adm-clip" :title="run.error">{{
                run.error
              }}</span>
            </td>
          </tr>
          <tr v-if="!loading && runs.length === 0">
            <td colspan="5" class="adm-empty">아직 실행 기록이 없어요.</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
