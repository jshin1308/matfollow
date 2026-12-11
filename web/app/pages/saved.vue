<script setup lang="ts">
import type { PlacePage } from '~/utils/publicApi'
import type { SavedList, SavedPlace } from '~/composables/useSaved'

// PUB-08 저장한 가게(FR-SAVE-01·02). 서버는 빈 틀만 그리고 목록은 이 기기의 저장소로 그린다.
// 가게 정보는 열 때 API로 다시 받아 폐업·볼 수 없는 가게를 표시한다.
definePageMeta({ layout: 'site' })
useSeoMeta({ title: `${siteText.saved.title} | ${siteText.brand}`, robots: 'noindex' })

const { saved, move, remove, restore } = useSaved()
const { show } = useToast()
const tab = ref<SavedList>('want')
const items = computed(() => saved.value.filter((p) => p.list === tab.value))

type Fresh = { status: string; visitCount: number; address: string } | 'gone'
const fresh = ref<Record<string, Fresh>>({})

/** 지금 탭의 가게를 6개씩 나눠 다시 읽는다. */
async function refresh(list: SavedPlace[]) {
  const todo = list.filter((p) => !(p.publicId in fresh.value))
  for (let i = 0; i < todo.length; i += 6) {
    await Promise.all(
      todo.slice(i, i + 6).map(async (p) => {
        try {
          const place = await $fetch<PlacePage>(
            publicApi(`/places/${encodeURIComponent(p.publicId)}`),
          )
          fresh.value[p.publicId] = {
            status: place.status,
            visitCount: place.visits.length,
            address: place.address,
          }
        } catch (error) {
          if ((error as { statusCode?: number }).statusCode === 404)
            fresh.value[p.publicId] = 'gone'
        }
      }),
    )
  }
}

watch(items, (list) => void refresh(list), { immediate: true })

function markVisited(place: SavedPlace) {
  move(place.publicId, 'visited')
  show(siteText.saved.moved, () => restore(place))
}

function drop(place: SavedPlace) {
  remove(place.publicId)
  show(siteText.saved.removed, () => restore(place))
}

function summary(place: SavedPlace) {
  const f = fresh.value[place.publicId]
  const known = f && f !== 'gone' ? f : null
  return {
    publicId: place.publicId,
    slug: place.slug,
    name: place.name,
    address: known?.address ?? '',
    status: known?.status ?? 'unknown',
    visitCount: known?.visitCount ?? 0,
    foodGroup: null,
    longitude: 0,
    latitude: 0,
  }
}
</script>

<template>
  <main class="page">
    <h1>{{ siteText.saved.title }}</h1>
    <p class="lead">{{ siteText.saved.notice }}</p>
    <div class="tabs" role="tablist">
      <button
        v-for="key in ['want', 'visited'] as const"
        :key="key"
        type="button"
        role="tab"
        class="chip"
        :aria-selected="tab === key"
        @click="tab = key"
      >
        {{ siteText.saved.tabs[key] }} {{ saved.filter((p) => p.list === key).length }}
      </button>
    </div>
    <ClientOnly>
      <SiteStateNotice v-if="items.length === 0" :message="siteText.saved.empty">
        <NuxtLink class="action action-primary" to="/">{{ siteText.saved.findOnMap }}</NuxtLink>
      </SiteStateNotice>
      <ul v-else class="card-list" role="tabpanel">
        <li v-for="place in items" :key="place.publicId" class="saved-item">
          <article v-if="fresh[place.publicId] === 'gone'" class="place-card" data-closed="true">
            <span class="place-card-name">{{ place.name }}</span>
            <p class="place-card-meta">{{ siteText.card.gone }}</p>
          </article>
          <SitePlaceCard
            v-else
            :place="summary(place)"
            :note="siteText.saved.savedOn(formatDate(place.savedAt))"
          />
          <div class="action-row">
            <button
              v-if="place.list === 'want'"
              type="button"
              class="action"
              @click="markVisited(place)"
            >
              {{ siteText.saved.markVisited }}
            </button>
            <button type="button" class="action" @click="drop(place)">
              {{ siteText.saved.remove }}
            </button>
          </div>
        </li>
      </ul>
    </ClientOnly>
  </main>
</template>
