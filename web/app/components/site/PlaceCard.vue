<script setup lang="ts">
import type { PlaceSummary } from '~/utils/publicApi'

// 가게 카드(화면 설계서 2.1). 카드 전체가 가게 페이지 링크이고, 저장 단추는 링크 밖에 따로 둔다.
const props = defineProps<{
  place: PlaceSummary
  distance?: number | null
  note?: string | null
}>()

const closed = computed(() => props.place.status === 'closed')
const area = computed(() => props.place.address.split(/\s+/).slice(0, 2).join(' '))
</script>

<template>
  <article class="place-card" :data-closed="closed">
    <NuxtLink class="place-card-name" :to="paths.place(place.publicId, place.slug)">{{
      place.name
    }}</NuxtLink>
    <p class="place-card-meta">
      {{ area
      }}<template v-if="distance != null">
        · {{ siteText.card.distance(formatDistance(distance)) }}</template
      >
    </p>
    <div class="place-card-extra">
      <span class="meta">{{ note ?? siteText.card.visited(place.visitCount) }}</span>
      <span v-if="closed" class="badge badge-closed"
        ><span aria-hidden="true">⊘</span>{{ siteText.common.closed }}</span
      >
    </div>
    <SiteSaveButton :place="place" />
  </article>
</template>
