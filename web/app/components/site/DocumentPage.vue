<script setup lang="ts">
import type { SiteDocument } from '~/utils/publicApi'

// PUB-11 약관·처리방침·공지. 게시한 최신 판을 보이고, ?version=으로 이전 판을 본다.
const props = defineProps<{ kind: 'terms' | 'privacy' | 'notice'; title: string; path: string }>()
const route = useRoute()
const version =
  typeof route.query.version === 'string' && /^\d{1,4}$/.test(route.query.version)
    ? route.query.version
    : null
const doc = await usePublicPage<SiteDocument>(
  `/site-documents/${props.kind}${version ? `?version=${version}` : ''}`,
)

useSiteSeo({
  title: `${props.title} | ${siteText.brand}`,
  description: `${siteText.brand} ${props.title}`,
  path: props.path,
})
</script>

<template>
  <main class="page">
    <h1>{{ title }}</h1>
    <p class="meta">
      {{ siteText.docs.version(doc.version) }}
      <template v-if="doc.effectiveOn">
        · {{ siteText.docs.effective(formatDate(doc.effectiveOn)) }}</template
      >
    </p>
    <section class="section">
      <SiteMarkdownView :source="doc.body ?? ''" />
    </section>
    <nav v-if="doc.versions.length > 1" :aria-label="siteText.docs.previous" class="section">
      <h2>{{ siteText.docs.previous }}</h2>
      <ul class="link-list">
        <li v-for="v in doc.versions" :key="v">
          <NuxtLink
            :to="{ path, query: { version: v } }"
            :aria-current="v === doc.version ? 'page' : undefined"
            >{{ siteText.docs.version(v) }}</NuxtLink
          >
        </li>
      </ul>
    </nav>
  </main>
</template>
