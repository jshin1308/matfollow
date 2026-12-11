<script setup lang="ts">
// 검색창(PUB-01). Enter → /search?q=. 영상 주소를 붙여 넣으면 /find?url=로 보낸다.
const route = useRoute()
const query = ref(typeof route.query.q === 'string' ? route.query.q : '')

watch(
  () => route.query.q,
  (q) => {
    if (typeof q === 'string') query.value = q
  },
)

async function submit() {
  const value = query.value.trim()
  if (!value) return
  if (looksLikeUrl(value)) {
    await navigateTo({ path: '/find', query: { url: value } })
  } else {
    await navigateTo({ path: '/search', query: { q: value.slice(0, 50) } })
  }
}
</script>

<template>
  <form class="search-box" role="search" action="/search" method="get" @submit.prevent="submit">
    <label class="visually-hidden" for="site-search">{{ siteText.header.searchLabel }}</label>
    <input
      id="site-search"
      v-model="query"
      name="q"
      type="search"
      maxlength="500"
      autocomplete="off"
      :placeholder="siteText.header.searchPlaceholder"
    />
    <button type="submit">{{ siteText.header.search }}</button>
  </form>
</template>
