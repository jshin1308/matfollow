<script setup lang="ts">
// ADM-12 콘텐츠 목록(FR-ADMIN-06). 검색어·상태는 주소에 남는다. 줄을 누르면 근거 등록(ADM-11).
import type { Schemas } from '~/utils/adminText'

definePageMeta({ layout: 'admin' })
useHead({ title: `콘텐츠 | ${loginMessages.productName}` })

const route = useRoute()
const can = useCan()
const q = ref(String(route.query.q ?? ''))
const status = computed(() => String(route.query.status ?? ''))
const list = useAdminList<Schemas['MediaSummary']>(
  () =>
    `/api/v1/admin/media-items${query({ q: route.query.q as string, status: status.value, pageSize: 20 })}`,
)

function search() {
  navigateTo({ query: { ...route.query, q: q.value.trim() || undefined } })
}
</script>

<template>
  <div class="adm-page">
    <div class="adm-head">
      <h1>
        콘텐츠
        <small v-if="list.totalSize.value !== null" class="adm-hint">{{
          list.totalSize.value
        }}</small>
      </h1>
      <NuxtLink v-if="can('media.edit')" to="/admin/media/new" class="adm-btn adm-btn-primary">
        새 콘텐츠
      </NuxtLink>
    </div>
    <form class="adm-row" role="search" @submit.prevent="search">
      <input
        v-model="q"
        class="adm-input adm-grow"
        type="search"
        placeholder="제목·채널"
        aria-label="제목·채널 검색"
      />
      <button class="adm-btn">찾기</button>
    </form>
    <nav class="adm-tabs" aria-label="상태">
      <NuxtLink
        v-for="tab in ['', 'draft', 'done', 'skipped']"
        :key="tab"
        :to="{ query: { ...route.query, status: tab || undefined } }"
        :aria-current="status === tab ? 'page' : undefined"
      >
        {{ tab ? label(adminLabels.media, tab) : '전체' }}
      </NuxtLink>
    </nav>
    <ProblemNotice v-if="list.error.value" :message="list.error.value" />
    <div class="adm-table-wrap">
      <table class="adm-table">
        <thead>
          <tr>
            <th>제목·채널</th>
            <th>게시일</th>
            <th>상태</th>
            <th class="num">공개/초안</th>
            <th>링크</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in list.items.value" :key="item.publicId">
            <td>
              <NuxtLink :to="`/admin/media/${item.publicId}`" class="adm-clip">
                {{ item.title || item.url }}
              </NuxtLink>
              <span class="adm-hint">
                {{ item.channelName
                }}<template v-if="item.programName"> · {{ item.programName }}</template>
                <template v-if="item.sponsored"> · 광고 표시</template>
              </span>
            </td>
            <td>{{ item.publishedOn }}</td>
            <td>{{ label(adminLabels.media, item.status) }}</td>
            <td class="num">{{ item.publishedVisits }}/{{ item.draftVisits }}</td>
            <td>
              <span class="adm-badge" :class="{ 'adm-badge-warn': item.linkStatus !== 'ok' }">
                {{ label(adminLabels.link, item.linkStatus) }}
              </span>
            </td>
          </tr>
          <tr v-if="!list.loading.value && list.items.value.length === 0">
            <td colspan="5" class="adm-empty">콘텐츠가 없어요.</td>
          </tr>
        </tbody>
      </table>
    </div>
    <button v-if="list.hasMore.value" type="button" class="adm-btn" @click="list.more">
      더 보기
    </button>
  </div>
</template>
