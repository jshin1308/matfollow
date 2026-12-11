<script setup lang="ts">
// ADM-13 인허가 연결 후보(FR-DATA-04). 직접 등록한 가게와 같은 상호가 50m 안에 인허가로 들어오면 여기 쌓인다.
// 연결하면 가게 출처가 인허가로 바뀌고 이후 영업 상태를 인허가가 맞춘다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `인허가 연결 후보 | ${loginMessages.productName}` })

const can = useCan()
const items = ref<Schemas['LicenseCandidate'][]>([])
const loading = ref(true)
const busy = ref<number | null>(null)
const message = ref('')

async function load() {
  loading.value = true
  try {
    items.value = (
      await apiGet<Schemas['LicenseCandidateList']>('/api/v1/admin/place-license-candidates')
    ).items
  } catch (error) {
    message.value = problemText(error)
  } finally {
    loading.value = false
  }
}

async function decide(candidate: Schemas['LicenseCandidate'], action: 'link' | 'reject') {
  busy.value = candidate.id
  message.value = ''
  try {
    await apiPost(`/api/v1/admin/place-license-candidates/${candidate.id}:${action}`)
  } catch (error) {
    message.value = problemText(error)
  } finally {
    busy.value = null
  }
  await load()
}

onMounted(load)
</script>

<template>
  <div class="adm-page">
    <h1>인허가 연결 후보</h1>
    <p class="adm-hint">
      같은 가게가 맞으면 연결하고, 다른 가게면 아니라고 표시해 주세요. 아니라고 한 후보는 다시
      나오지 않아요.
    </p>
    <ProblemNotice v-if="message" :message="message" />
    <div class="adm-table-wrap">
      <table class="adm-table">
        <thead>
          <tr>
            <th>직접 등록한 가게</th>
            <th>인허가 식당</th>
            <th>찾은 때</th>
            <th />
          </tr>
        </thead>
        <tbody>
          <tr v-for="candidate in items" :key="candidate.id">
            <td>
              <NuxtLink :to="`/admin/places/${candidate.placePublicId}`">{{
                candidate.placeName
              }}</NuxtLink>
              <span class="adm-hint adm-clip">{{ candidate.placeAddress }}</span>
            </td>
            <td>
              {{ candidate.licenseName }}
              <span v-if="!candidate.licenseOpen" class="adm-badge adm-badge-warn">폐업</span>
              <span class="adm-hint adm-clip">{{ candidate.licenseAddress }}</span>
            </td>
            <td>{{ shortDateTime(candidate.createdAt) }}</td>
            <td>
              <div v-if="can('place.edit')" class="adm-row">
                <button
                  type="button"
                  class="adm-btn adm-btn-primary"
                  :disabled="busy === candidate.id"
                  @click="decide(candidate, 'link')"
                >
                  연결
                </button>
                <button
                  type="button"
                  class="adm-btn"
                  :disabled="busy === candidate.id"
                  @click="decide(candidate, 'reject')"
                >
                  다른 가게
                </button>
              </div>
            </td>
          </tr>
          <tr v-if="!loading && items.length === 0">
            <td colspan="4" class="adm-empty">확인할 후보가 없어요.</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
