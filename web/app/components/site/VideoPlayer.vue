<script setup lang="ts">
import type { VisitView } from '~/utils/publicApi'

// 영상 칸(화면 설계서 2.4, FR-PLACE-03·04). 자동 재생하지 않고, 장면 시각 단추를 누르면 그 초부터 재생한다.
// 광고 표시 배지는 플레이어 위쪽 바깥에 두고, 플레이어 위에는 아무것도 겹치지 않는다.
const props = defineProps<{
  media: VisitView['media']
  sceneSec?: number | null
}>()

const start = ref(props.sceneSec ?? 0)
const autoplay = ref(false)
const helpOpen = ref(false)

const src = computed(() => {
  const base = embedUrl(props.media.externalId, start.value)
  return base && autoplay.value ? `${base}&autoplay=1` : base
})
const available = computed(() => props.media.linkStatus === 'ok' && src.value !== null)

/** 장면부터 재생. 사용자가 누른 동작이라 자동 재생 제한에 걸리지 않는다. */
function play(seconds: number) {
  start.value = seconds
  autoplay.value = true
  trackEvent('video_play', { props: { mediaId: props.media.publicId } })
}

defineExpose({ play })
</script>

<template>
  <div class="visit-badges">
    <button
      v-if="media.sponsored"
      type="button"
      class="badge badge-sponsored"
      :aria-expanded="helpOpen"
      @click="helpOpen = !helpOpen"
    >
      <span aria-hidden="true">ⓘ</span>{{ siteText.badge.sponsored }}
    </button>
    <slot name="badges" />
  </div>
  <p v-if="helpOpen" class="meta">{{ siteText.badge.sponsoredHelp }}</p>
  <div v-if="available" class="video-frame">
    <iframe
      :key="src ?? ''"
      :src="src ?? undefined"
      :title="siteText.video.frameTitle(media.title ?? '')"
      loading="lazy"
      allow="
        accelerometer;
        autoplay;
        clipboard-write;
        encrypted-media;
        gyroscope;
        picture-in-picture;
      "
      referrerpolicy="strict-origin-when-cross-origin"
      allowfullscreen
    />
  </div>
  <div v-else class="video-missing">
    <span>{{ siteText.video.unavailable }}</span>
    <a :href="media.url" target="_blank" rel="noopener">{{ siteText.video.openOnYoutube }}</a>
  </div>
  <div v-if="available && sceneSec" class="visit-line">
    <button
      type="button"
      class="scene-chip"
      :aria-label="siteText.video.sceneLabel(formatScene(sceneSec))"
      @click="play(sceneSec)"
    >
      {{ siteText.video.fromScene(formatScene(sceneSec)) }}
    </button>
  </div>
</template>
