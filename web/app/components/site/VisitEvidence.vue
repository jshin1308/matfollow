<script setup lang="ts">
import type { VisitView } from '~/utils/publicApi'

// 근거 한 건(FR-PLACE-02~04): 플레이어, "○○ 영상에서 다녀감", 게시일, 방문 요약, 먹은 메뉴.
const props = defineProps<{ visit: VisitView }>()

const NEW_DAYS = 7
const isNew = computed(() => {
  const published = new Date(`${props.visit.media.publishedOn}T00:00:00+09:00`).getTime()
  return Date.now() - published < NEW_DAYS * 24 * 60 * 60 * 1000
})
</script>

<template>
  <div class="visit">
    <SiteVideoPlayer :media="visit.media" :scene-sec="visit.sceneSec">
      <template #badges>
        <span v-if="visit.beforeOwnerChange" class="badge badge-muted">{{
          siteText.badge.beforeOwner
        }}</span>
        <span v-if="isNew" class="badge badge-new">{{ siteText.badge.newVideo }}</span>
      </template>
    </SiteVideoPlayer>
    <p class="meta">
      <template v-for="person in visit.people" :key="person.name">
        <NuxtLink
          v-if="person.publicId && person.slug"
          :to="paths.person(person.publicId, person.slug)"
          >{{ person.name }}</NuxtLink
        >
        <span v-else>{{ person.name }}</span> ·
      </template>
      {{ siteText.visit.sentence(visit.channel.name) }} · {{ formatDate(visit.media.publishedOn) }}
    </p>
    <p v-if="visit.summary" class="visit-summary">“{{ visit.summary }}”</p>
    <p v-if="visit.menus.length > 0" class="visit-menus">
      {{ siteText.visit.menus }}: {{ visit.menus.map((m) => m.name).join(', ') }}
    </p>
    <NuxtLink class="meta" :to="paths.media(visit.media.publicId)">{{
      visit.media.title ?? siteText.visit.show
    }}</NuxtLink>
  </div>
</template>
