<script setup lang="ts">
import type { SearchResult } from '~/utils/publicApi'

// PUB-07 검색 결과(FR-SEARCH-01~03). 띄어쓰기·기호를 무시하고 초성으로도 찾는다(서버 검색 키).
definePageMeta({ layout: 'site' })

const route = useRoute()
const q = computed(() => (typeof route.query.q === 'string' ? route.query.q.trim() : ''))
useSeoMeta({
  title: () =>
    `${q.value ? siteText.search.title(q.value) : siteText.header.search} | ${siteText.brand}`,
  robots: 'noindex',
})

if (q.value && looksLikeUrl(q.value)) {
  await navigateTo({ path: '/find', query: { url: q.value } }, { replace: true })
}

const { data, error } = await useAsyncData(
  'search',
  () =>
    q.value && q.value.length <= 50
      ? $fetch<SearchResult>(publicApi('/search'), { query: { q: q.value } })
      : Promise.resolve(null),
  { watch: [q] },
)

const total = computed(() =>
  data.value ? data.value.places.length + data.value.people.length + data.value.channels.length : 0,
)

// 검색어와 결과 수(FR-EVT-01, FR-SEARCH-03). 긴 숫자는 서버가 가린다.
watch(
  data,
  (result) => {
    if (!result || !import.meta.client) return
    trackEvent(total.value === 0 ? 'search_zero' : 'search', {
      props: { query: q.value, resultCount: total.value },
    })
  },
  { immediate: true },
)
</script>

<template>
  <main class="page">
    <h1>{{ q ? siteText.search.title(q) : siteText.header.search }}</h1>
    <p v-if="!q" class="lead">{{ siteText.search.prompt }}</p>
    <p v-else-if="q.length > 50" class="lead">{{ siteText.search.tooLong }}</p>
    <SiteStateNotice v-else-if="error" :message="siteText.common.loadFailed">
      <button type="button" class="action" @click="refreshNuxtData('search')">
        {{ siteText.common.retry }}
      </button>
    </SiteStateNotice>
    <template v-else-if="data">
      <div aria-live="polite">
        <SiteStateNotice v-if="total === 0" :message="siteText.search.empty(q)">
          <NuxtLink class="action action-primary" to="/find">{{
            siteText.search.byVideo
          }}</NuxtLink>
          <NuxtLink
            class="action"
            :to="{ path: '/contact', query: { type: 'video_submission' } }"
            >{{ siteText.search.report }}</NuxtLink
          >
        </SiteStateNotice>
        <p v-else class="visually-hidden">{{ siteText.search.count(data.places.length) }}</p>
      </div>
      <section v-if="data.places.length > 0" class="section">
        <h2>{{ siteText.search.places }}</h2>
        <ul class="card-list">
          <li v-for="p in data.places" :key="p.publicId">
            <SitePlaceCard :place="summaryOfCard(p)" />
          </li>
        </ul>
      </section>
      <section v-if="data.people.length + data.channels.length > 0" class="section">
        <h2>{{ siteText.search.people }}</h2>
        <ul class="link-list">
          <li v-for="person in data.people" :key="person.publicId">
            <NuxtLink :to="paths.person(person.publicId, person.slug)">{{ person.name }}</NuxtLink>
          </li>
          <li v-for="channel in data.channels" :key="channel.name">
            <NuxtLink v-if="channel.personId" :to="`/c/${channel.personId}`">{{
              channel.name
            }}</NuxtLink>
            <span v-else>{{ channel.name }}</span>
          </li>
        </ul>
      </section>
    </template>
  </main>
</template>
