<script setup lang="ts">
import type { PersonPage } from '~/utils/publicApi'

// PUB-04 출연자가 다녀간 가게. 사진 없이 이니셜, 맨 아래 관계 없음 고지(POL-NAME-04).
definePageMeta({ layout: 'site' })

const route = useRoute()
const person = await usePublicPage<PersonPage>(
  `/people/${encodeURIComponent(String(route.params.id))}`,
)
const p = person.value

if (route.params.slug !== p.slug) {
  await navigateTo(
    { path: paths.person(p.publicId, p.slug), query: route.query },
    { redirectCode: 301 },
  )
}

const path = paths.person(p.publicId, p.slug)
const mainChannel = p.channels[0]?.name ?? null
const heading = siteText.person.title(p.name, mainChannel, p.places.length)

// 지역 칩: 주소 앞 두 마디(시·도 시·군·구). 여러 지역일 때만 보인다.
const regionOf = (address: string) => address.split(/\s+/).slice(0, 2).join(' ')
const regions = [...new Set(p.places.map((pl) => regionOf(pl.address)))]
const region = ref<string | null>(null)
const places = computed(() =>
  p.places.filter((pl) => region.value === null || regionOf(pl.address) === region.value),
)

useSiteSeo({
  title: `${heading} | ${siteText.brand}`,
  description: `${heading}. ${siteText.person.disclaimer}`,
  path,
  indexable: p.indexable,
})
</script>

<template>
  <main class="page">
    <div class="person-head">
      <span class="initial" aria-hidden="true">{{ person.name.slice(0, 1) }}</span>
      <h1>{{ heading }}</h1>
    </div>
    <p v-if="person.channels.length > 0" class="meta">
      {{ siteText.person.channels }}:
      {{
        person.channels
          .map((c) => (c.programName ? `${c.name} · ${c.programName}` : c.name))
          .join(', ')
      }}
    </p>
    <div class="action-row page-actions">
      <NuxtLink
        class="action action-primary"
        :to="{ path: '/', query: { person: person.publicId } }"
        >{{ siteText.person.onMap }}</NuxtLink
      >
      <SiteShareButton :path="path" :title="heading" />
    </div>
    <div
      v-if="regions.length > 1"
      class="chips"
      role="group"
      :aria-label="siteText.person.allRegions"
    >
      <button type="button" class="chip" :aria-pressed="region === null" @click="region = null">
        {{ siteText.person.allRegions }}
      </button>
      <button
        v-for="r in regions"
        :key="r"
        type="button"
        class="chip"
        :aria-pressed="region === r"
        @click="region = r"
      >
        {{ r }}
      </button>
    </div>
    <section class="section">
      <ul class="card-list">
        <li v-for="pl in places" :key="pl.publicId">
          <SitePlaceCard :place="summaryOfCard(pl)" />
        </li>
      </ul>
    </section>
    <p class="meta">{{ siteText.person.disclaimer }}</p>
  </main>
</template>
