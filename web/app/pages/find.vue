<script setup lang="ts">
import type { MediaPage } from '~/utils/publicApi'

// PUB-06 영상 링크로 찾기(FR-FIND-01~04). 서버만 주소를 해석하고 화면은 형식만 본다.
// 가게 1곳이면 그 근거를 펼친 가게 페이지로, 2곳 이상이면 영상 페이지로 바로 간다.
definePageMeta({ layout: 'site' })
useSeoMeta({ title: `${siteText.find.title} | ${siteText.brand}`, robots: 'noindex' })

const route = useRoute()
const url = computed(() => (typeof route.query.url === 'string' ? route.query.url.trim() : ''))
const input = ref(url.value)
const formatError = computed(() => (url.value.length > 500 ? siteText.find.tooLong : null))

const { data, error } = await useAsyncData(
  'find',
  () =>
    url.value && !formatError.value
      ? $fetch<MediaPage>(publicApi('/media:lookup'), { query: { url: url.value } })
      : Promise.resolve(null),
  { watch: [url] },
)

const status = computed(() => {
  if (!url.value) return 'idle'
  if (formatError.value) return 'format'
  const code = (error.value as { statusCode?: number } | null)?.statusCode
  if (code === 400) return 'unsupported'
  if (code === 404) return 'notFound'
  if (error.value) return 'error'
  return data.value ? 'found' : 'idle'
})

// 영상 링크로 찾기 결과(FR-EVT-01).
watch(
  status,
  (value) => {
    if (import.meta.client && ['found', 'notFound', 'unsupported', 'format'].includes(value)) {
      trackEvent('find_lookup', { props: { result: value } })
    }
  },
  { immediate: true },
)

watch(
  data,
  async (media) => {
    if (!media) return
    const only = media.places.length === 1 ? media.places[0] : undefined
    if (only) {
      await navigateTo(
        {
          path: paths.place(only.place.publicId, only.place.slug),
          query: { v: media.media.publicId },
        },
        { replace: true },
      )
    } else {
      await navigateTo(paths.media(media.media.publicId), { replace: true })
    }
  },
  { immediate: true },
)

async function submit() {
  const value = input.value.trim()
  if (!value) return
  await navigateTo({ path: '/find', query: { url: value } })
}
</script>

<template>
  <main class="page">
    <h1>{{ siteText.find.title }}</h1>
    <form class="form-row" @submit.prevent="submit">
      <label class="visually-hidden" for="find-url">{{ siteText.find.label }}</label>
      <input
        id="find-url"
        v-model="input"
        type="url"
        inputmode="url"
        maxlength="500"
        :placeholder="siteText.find.placeholder"
      />
      <button type="submit" class="action action-primary" :disabled="input.trim() === ''">
        {{ siteText.find.action }}
      </button>
    </form>
    <p class="meta">{{ siteText.find.help }}</p>

    <section v-if="status !== 'idle' && status !== 'found'" class="section" aria-live="polite">
      <SiteStateNotice v-if="status === 'notFound'" :message="siteText.find.notFound">
        <NuxtLink
          class="action action-primary"
          :to="{ path: '/contact', query: { type: 'video_submission', url } }"
          >{{ siteText.find.submit }}</NuxtLink
        >
        <NuxtLink class="action" to="/">{{ siteText.common.home }}</NuxtLink>
      </SiteStateNotice>
      <SiteStateNotice
        v-else-if="status === 'unsupported' || status === 'format'"
        :message="formatError ?? siteText.find.unsupported"
      >
        <NuxtLink class="action" to="/search">{{ siteText.find.searchInstead }}</NuxtLink>
      </SiteStateNotice>
      <SiteStateNotice v-else :message="siteText.common.loadFailed">
        <button type="button" class="action" @click="refreshNuxtData('find')">
          {{ siteText.common.retry }}
        </button>
      </SiteStateNotice>
      <ul v-if="status === 'unsupported'" class="meta">
        <li v-for="example in siteText.find.examples" :key="example">{{ example }}</li>
      </ul>
    </section>
  </main>
</template>
