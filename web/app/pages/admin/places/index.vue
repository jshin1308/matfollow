<script setup lang="ts">
// ADM-13 가게 목록(FR-ADMIN-15). 검색어·영업 상태·휴지통은 주소에 남는다.
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `가게 | ${loginMessages.productName}` })

const route = useRoute()
const q = ref(String(route.query.q ?? ''))
const status = computed(() => String(route.query.status ?? ''))
const deleted = computed(() => route.query.deleted === 'true')
const list = useAdminList<Schemas['PlaceSummary']>(
  () =>
    `/api/v1/admin/places${query({
      q: route.query.q as string,
      status: status.value,
      deleted: deleted.value || undefined,
      pageSize: 20,
    })}`,
)

function search() {
  navigateTo({ query: { ...route.query, q: q.value.trim() || undefined } })
}
</script>

<template>
  <div class="adm-page">
    <h1>
      가게
      <small v-if="list.totalSize.value !== null" class="adm-hint">{{
        list.totalSize.value
      }}</small>
    </h1>
    <p class="adm-hint">
      새 가게는 근거 등록 화면에서 인허가 식당을 고르거나 직접 등록해 만들어요. 직접 등록한 가게와
      같은 곳으로 보이는 인허가 식당은
      <NuxtLink to="/admin/places/license-candidates">인허가 연결 후보</NuxtLink>에 모여요.
    </p>
    <form class="adm-row" role="search" @submit.prevent="search">
      <input
        v-model="q"
        class="adm-input adm-grow"
        type="search"
        placeholder="상호·별칭·초성"
        aria-label="가게 검색"
      />
      <button class="adm-btn">찾기</button>
    </form>
    <nav class="adm-tabs" aria-label="영업 상태">
      <NuxtLink
        v-for="tab in ['', 'open', 'closed', 'unknown']"
        :key="tab"
        :to="{ query: { ...route.query, status: tab || undefined, deleted: undefined } }"
        :aria-current="!deleted && status === tab ? 'page' : undefined"
      >
        {{ tab ? label(adminLabels.place, tab) : '전체' }}
      </NuxtLink>
      <NuxtLink
        :to="{ query: { ...route.query, status: undefined, deleted: 'true' } }"
        :aria-current="deleted ? 'page' : undefined"
      >
        휴지통
      </NuxtLink>
    </nav>
    <ProblemNotice v-if="list.error.value" :message="list.error.value" />
    <div class="adm-table-wrap">
      <table class="adm-table">
        <thead>
          <tr>
            <th>상호·주소</th>
            <th>출처</th>
            <th>영업 상태</th>
            <th class="num">공개 근거</th>
            <th>마지막 확인</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="place in list.items.value" :key="place.publicId">
            <td>
              <NuxtLink :to="`/admin/places/${place.publicId}`">{{ place.name }}</NuxtLink>
              <span class="adm-hint adm-clip">{{ place.address }}</span>
            </td>
            <td>{{ label(adminLabels.placeSource, place.source) }}</td>
            <td>
              <span class="adm-badge" :class="{ 'adm-badge-warn': place.status === 'closed' }">
                {{ label(adminLabels.place, place.status) }}
              </span>
            </td>
            <td class="num">{{ place.publishedVisits }}</td>
            <td>{{ place.verifiedAt ? shortDateTime(place.verifiedAt) : '없음' }}</td>
          </tr>
          <tr v-if="!list.loading.value && list.items.value.length === 0">
            <td colspan="5" class="adm-empty">가게가 없어요.</td>
          </tr>
        </tbody>
      </table>
    </div>
    <button v-if="list.hasMore.value" type="button" class="adm-btn" @click="list.more">
      더 보기
    </button>
  </div>
</template>
