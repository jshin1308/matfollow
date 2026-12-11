<script setup lang="ts">
import type { PlacePage, VisitView } from '~/utils/publicApi'

// PUB-02 가게 페이지(FR-PLACE-01~13). 서버에서 그리고, 이름 부분이 다르면 바른 주소로 301 이동한다.
definePageMeta({ layout: 'site' })

const route = useRoute()
const id = String(route.params.id)
const place = await usePublicPage<PlacePage>(`/places/${encodeURIComponent(id)}`)
const p = place.value

if (route.params.slug !== p.slug) {
  await navigateTo(
    { path: paths.place(p.publicId, p.slug), query: route.query },
    { redirectCode: 301 },
  )
}

const path = paths.place(p.publicId, p.slug)

// 영상 링크로 찾기에서 왔으면(?v=) 그 근거를 맨 위에 펼친다.
const visits = computed<VisitView[]>(() => {
  const from = typeof route.query.v === 'string' ? route.query.v : null
  const list = [...p.visits]
  const index = from ? list.findIndex((v) => v.media.publicId === from) : -1
  if (index > 0) list.unshift(...list.splice(index, 1))
  return list
})
const showAll = ref(false)
const firstVisit = computed(() => visits.value[0])
const otherVisits = computed(() => visits.value.slice(1))

// 근거 문장의 이름: 출연자 이름(없으면 채널 이름).
const who = (v: VisitView) => v.people[0]?.name ?? v.channel.name
const names = [...new Set(p.visits.map(who))]
const area = p.address.split(/\s+/).slice(0, 2).join(' ')
const closed = p.status === 'closed'
const mapLinks = p.links.filter((l) => l.kind === 'map')
const officialLinks = p.links.filter((l) => l.kind === 'official' || l.kind === 'sns')
const verified = formatDate(p.verifiedAt)
const pin = {
  publicId: p.publicId,
  slug: p.slug,
  name: p.name,
  address: p.address,
  status: p.status,
  visitCount: p.visits.length,
  foodGroup: p.foodGroup,
  longitude: p.location.longitude,
  latitude: p.location.latitude,
}
const { show } = useToast()

async function copyAddress() {
  try {
    await navigator.clipboard.writeText(p.address)
    show(siteText.place.addressCopied)
  } catch {
    show(siteText.share.failed)
  }
}

const title = `${p.name} - ${siteText.place.titleSuffix(names[0] ?? siteText.brand, names.length - 1)} | ${siteText.brand}`
const summary = p.visits.find((v) => v.summary)?.summary
const config = useRuntimeConfig()
const pageUrl = new URL(path, config.public.siteUrl).toString()

useSiteSeo({
  title,
  description: [summary, `${area} · ${siteText.card.visited(p.visits.length)}`]
    .filter(Boolean)
    .join(' '),
  path,
  indexable: p.indexable,
  jsonLd: [
    {
      '@context': 'https://schema.org',
      '@type': 'Restaurant',
      name: p.name,
      url: pageUrl,
      address: { '@type': 'PostalAddress', streetAddress: p.address, addressCountry: 'KR' },
      geo: {
        '@type': 'GeoCoordinates',
        latitude: p.location.latitude,
        longitude: p.location.longitude,
      },
      ...(p.verifiedAt ? { dateModified: p.verifiedAt } : {}),
      openingHoursSpecification: p.hours
        .filter((h) => !h.dayOff && h.opensAt && h.closesAt)
        .map((h) => ({
          '@type': 'OpeningHoursSpecification',
          dayOfWeek: `https://schema.org/${['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'][h.weekday - 1]}`,
          opens: formatClock(h.opensAt),
          closes: formatClock(h.closesAt),
        })),
    },
    ...p.visits
      .filter((v) => v.media.externalId)
      .map((v) => ({
        '@context': 'https://schema.org',
        '@type': 'VideoObject',
        name: v.media.title ?? siteText.media.untitled(v.channel.name),
        description: v.summary ?? `${p.name} ${siteText.visit.sentence(v.channel.name)}`,
        uploadDate: v.media.publishedOn,
        thumbnailUrl: `https://i.ytimg.com/vi/${v.media.externalId}/hqdefault.jpg`,
        embedUrl: `https://www.youtube-nocookie.com/embed/${v.media.externalId}`,
        url: v.media.url,
      })),
  ],
})
</script>

<template>
  <div>
    <main class="page">
      <p v-if="closed" class="closed-banner" role="status">
        <span aria-hidden="true">⊘ </span
        >{{ siteText.place.closedBanner(formatDate(place.closedOn)) }}
      </p>
      <h1>{{ place.name }}</h1>
      <p class="meta">
        {{ area }}
        <span v-if="closed" class="badge badge-closed"
          ><span aria-hidden="true">⊘</span>{{ siteText.common.closed }}</span
        >
      </p>

      <section v-if="closed && place.nearbyPlaces.length > 0" id="nearby" class="section">
        <h2>{{ siteText.place.nearby }}</h2>
        <ul class="card-list">
          <li v-for="near in place.nearbyPlaces" :key="near.publicId">
            <SitePlaceCard :place="summaryOfCard(near)" />
          </li>
        </ul>
      </section>

      <section class="section" aria-labelledby="evidence-title">
        <h2 id="evidence-title">{{ siteText.place.evidence(place.visits.length) }}</h2>
        <SiteVisitEvidence v-if="firstVisit" :visit="firstVisit" />
        <template v-if="otherVisits.length > 0">
          <template v-if="showAll">
            <SiteVisitEvidence
              v-for="visit in otherVisits"
              :key="visit.media.publicId"
              :visit="visit"
            />
          </template>
          <button type="button" class="action" :aria-expanded="showAll" @click="showAll = !showAll">
            {{ showAll ? siteText.visit.collapse : siteText.visit.others(otherVisits.length) }}
          </button>
        </template>
      </section>

      <section class="section" aria-labelledby="location-title">
        <h2 id="location-title">{{ siteText.place.location }}</h2>
        <NuxtLink
          class="small-map"
          :to="{
            path: '/',
            query: {
              place: place.publicId,
              lat: place.location.latitude,
              lng: place.location.longitude,
              z: 16,
            },
          }"
          :aria-label="siteText.place.smallMap"
        >
          <ClientOnly>
            <SiteMapView
              :places="[pin]"
              :center="[place.location.longitude, place.location.latitude]"
              :zoom="15"
              :interactive="false"
            />
          </ClientOnly>
        </NuxtLink>
        <p class="visit-line">
          <span>{{ place.address }}</span>
          <button type="button" class="action" @click="copyAddress">
            {{ siteText.place.copyAddress }}
          </button>
        </p>
        <ul v-if="mapLinks.length > 0" class="link-list">
          <li v-for="link in mapLinks" :key="link.service">
            <a :href="link.url" target="_blank" rel="noopener">{{
              siteText.place.mapOn(siteText.place.linkServices[link.service] ?? link.service)
            }}</a>
          </li>
        </ul>
      </section>

      <section v-if="place.hours.length > 0" class="section" aria-labelledby="hours-title">
        <h2 id="hours-title">{{ siteText.place.hours }}</h2>
        <SiteHoursTable :hours="place.hours" :timezone="place.timezone" />
      </section>

      <section class="section" aria-labelledby="more-title">
        <h2 id="more-title">{{ siteText.place.more }}</h2>
        <ul v-if="officialLinks.length > 0" class="link-list">
          <li v-for="link in officialLinks" :key="link.service">
            <a :href="link.url" target="_blank" rel="noopener">{{
              siteText.place.linkServices[link.service] ?? link.service
            }}</a>
          </li>
        </ul>
        <p v-if="verified" class="meta">{{ siteText.place.verified(verified) }}</p>
        <ul class="link-list">
          <li>
            <NuxtLink
              :to="{ path: '/contact', query: { type: 'info_error', place: place.publicId } }"
              >{{ siteText.place.suggest }}</NuxtLink
            >
          </li>
          <li>
            <NuxtLink
              :to="{ path: '/contact', query: { requester: 'owner', place: place.publicId } }"
              >{{ siteText.place.ownerContact }}</NuxtLink
            >
          </li>
        </ul>
      </section>
    </main>
    <SiteActionBar :place="place" :path="path" />
  </div>
</template>
