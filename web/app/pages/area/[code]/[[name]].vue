<script setup lang="ts">
import type { AreaPage } from '~/utils/publicApi'

// PUB-05 지역별 유튜버 맛집. 주소는 /area/{시·군·구 코드}/{지역 이름}(결정 기록 0032). 기준(가게 5곳) 미달 지역은 404.
definePageMeta({ layout: 'site' })

const route = useRoute()
const area = await usePublicPage<AreaPage>(
  `/areas/${encodeURIComponent(String(route.params.code))}`,
)
const a = area.value
if (!a.indexable) {
  throw createError({ status: 404, fatal: true })
}
if (route.params.name !== areaSlug(a.name)) {
  await navigateTo(paths.area(a.sigunguCode, a.name), { redirectCode: 301 })
}

const path = paths.area(a.sigunguCode, a.name)
const heading = siteText.area.title(a.name, a.places.length)
const center = {
  lat: a.places.reduce((s, p) => s + p.location.latitude, 0) / a.places.length,
  lng: a.places.reduce((s, p) => s + p.location.longitude, 0) / a.places.length,
}

useSiteSeo({
  title: `${heading} | ${siteText.brand}`,
  description: siteText.area.description(a.name),
  path,
})
</script>

<template>
  <main class="page">
    <h1>{{ heading }}</h1>
    <p class="lead">{{ siteText.area.description(area.name) }}</p>
    <div class="action-row page-actions">
      <NuxtLink
        class="action action-primary"
        :to="{ path: '/', query: { lat: center.lat, lng: center.lng, z: 14 } }"
        >{{ siteText.area.onMap }}</NuxtLink
      >
      <SiteShareButton :path="path" :title="heading" />
    </div>
    <section class="section">
      <ul class="card-list">
        <li v-for="p in area.places" :key="p.publicId">
          <SitePlaceCard :place="summaryOfCard(p)" />
        </li>
      </ul>
    </section>
  </main>
</template>
