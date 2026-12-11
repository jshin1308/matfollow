<script setup lang="ts">
import type { MediaPage } from '~/utils/publicApi'

// PUB-03 이 영상 속 맛집. 공개 근거가 없으면 API가 404를 준다(검색엔진에 빈 페이지를 보이지 않음).
definePageMeta({ layout: 'site' })

const route = useRoute()
const media = await usePublicPage<MediaPage>(
  `/media/${encodeURIComponent(String(route.params.id))}`,
)
const m = media.value
const path = paths.media(m.media.publicId)

// 장면 시각 순. 장면 시각이 없는 근거는 뒤로.
const scenes = [...m.places].sort(
  (a, b) => (a.visit.sceneSec ?? Infinity) - (b.visit.sceneSec ?? Infinity),
)
const firstScene = scenes[0]?.visit.sceneSec ?? null
const heading = siteText.media.title(
  m.media.title ?? siteText.media.untitled(m.channel.name),
  m.places.length,
)
const player = ref<{ play: (seconds: number) => void } | null>(null)

function playScene(seconds: number) {
  player.value?.play(seconds)
  document.getElementById('media-player')?.scrollIntoView({ block: 'start' })
}

const pins = scenes.map((s) => summaryOfCard(s.place))
const center: [number, number] = [
  pins.reduce((sum, p) => sum + p.longitude, 0) / Math.max(pins.length, 1),
  pins.reduce((sum, p) => sum + p.latitude, 0) / Math.max(pins.length, 1),
]

useSiteSeo({
  title: `${heading} | ${siteText.brand}`,
  description: siteText.media.description(m.channel.name, m.places.length),
  path,
  jsonLd: [
    {
      '@context': 'https://schema.org',
      '@type': 'VideoObject',
      name: m.media.title ?? siteText.media.untitled(m.channel.name),
      description: siteText.media.description(m.channel.name, m.places.length),
      uploadDate: m.media.publishedOn,
      ...(m.media.externalId
        ? {
            thumbnailUrl: `https://i.ytimg.com/vi/${m.media.externalId}/hqdefault.jpg`,
            embedUrl: `https://www.youtube-nocookie.com/embed/${m.media.externalId}`,
          }
        : {}),
      url: m.media.url,
    },
    {
      '@context': 'https://schema.org',
      '@type': 'ItemList',
      itemListElement: scenes.map((s, i) => ({
        '@type': 'ListItem',
        position: i + 1,
        name: s.place.name,
        url: new URL(
          paths.place(s.place.publicId, s.place.slug),
          useRuntimeConfig().public.siteUrl,
        ).toString(),
      })),
    },
  ],
})
</script>

<template>
  <main class="page">
    <h1>{{ heading }}</h1>
    <p class="meta">
      <template v-for="person in media.people" :key="person.name">
        <NuxtLink
          v-if="person.publicId && person.slug"
          :to="paths.person(person.publicId, person.slug)"
          >{{ person.name }}</NuxtLink
        >
        <span v-else>{{ person.name }}</span> ·
      </template>
      {{ media.channel.name
      }}<template v-if="media.programName"> · {{ media.programName }}</template> ·
      {{ formatDate(media.media.publishedOn) }}
    </p>

    <section id="media-player" class="section">
      <SiteVideoPlayer ref="player" :media="media.media" :scene-sec="firstScene" />
    </section>

    <section class="section" aria-labelledby="places-title">
      <h2 id="places-title">{{ siteText.media.places }}</h2>
      <ol class="scene-list">
        <li v-for="item in scenes" :key="item.place.publicId">
          <div v-if="item.visit.sceneSec != null && media.media.linkStatus === 'ok'">
            <button
              type="button"
              class="scene-chip"
              :aria-label="siteText.video.sceneLabel(formatScene(item.visit.sceneSec))"
              @click="playScene(item.visit.sceneSec)"
            >
              {{ siteText.media.scene(formatScene(item.visit.sceneSec)) }}
            </button>
          </div>
          <SitePlaceCard :place="summaryOfCard(item.place)" :note="item.visit.summary" />
        </li>
      </ol>
    </section>

    <section v-if="pins.length > 1" class="section">
      <div class="small-map media-map">
        <ClientOnly>
          <SiteMapView
            :places="pins"
            :center="center"
            :zoom="13"
            @select="
              (id) => navigateTo(paths.place(id, pins.find((p) => p.publicId === id)?.slug ?? ''))
            "
          />
        </ClientOnly>
      </div>
    </section>

    <div class="action-row">
      <SiteShareButton :path="path" :title="heading" />
    </div>
  </main>
</template>
