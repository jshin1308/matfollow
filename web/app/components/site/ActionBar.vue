<script setup lang="ts">
import type { PlacePage } from '~/utils/publicApi'
import type { DirectionsApp } from '~/utils/directions'

// 화면 아래 고정 행동 막대(화면 설계서 2.5·2.6, FR-PLACE-07·08). 길찾기는 고른 앱을 기기에 기억하고 다음부터 바로 넘긴다.
const props = defineProps<{ place: PlacePage; path: string }>()
const config = useRuntimeConfig()

const dialog = ref<HTMLDialogElement | null>(null)
const remember = ref(true)
const apps = ref<DirectionsApp[]>(['kakao'])
const chosen = ref<DirectionsApp | null>(null)

onMounted(() => {
  apps.value = availableApps()
  const app = rememberedApp()
  chosen.value = app && apps.value.includes(app) ? app : null
})

const booking = computed(() => props.place.links.find((l) => l.kind === 'booking'))
const appName = computed(() => new URL(config.public.siteUrl).host)

function go(app: DirectionsApp) {
  trackEvent('directions_click', {
    placeId: props.place.publicId,
    props: { app: app === 'kakao' ? 'kakao_map' : 'naver_map' },
  })
  flushEvents()
  const url = directionsUrl(
    app,
    {
      name: props.place.name,
      latitude: props.place.location.latitude,
      longitude: props.place.location.longitude,
    },
    appName.value,
  )
  window.location.href = url
}

function directions() {
  if (chosen.value) go(chosen.value)
  else dialog.value?.showModal()
}

function pick(app: DirectionsApp) {
  if (remember.value) {
    rememberApp(app)
    chosen.value = app
  }
  dialog.value?.close()
  go(app)
}

function change() {
  rememberApp(null)
  chosen.value = null
  dialog.value?.showModal()
}
</script>

<template>
  <div class="action-bar-wrap">
    <p v-if="chosen && place.status !== 'closed'" class="action-bar-note">
      {{ siteText.directions.current(siteText.directions.apps[chosen] ?? '') }} ·
      <button type="button" class="link-button" @click="change">
        {{ siteText.directions.change }}
      </button>
    </p>
    <div class="action-bar">
      <template v-if="place.status === 'closed'">
        <NuxtLink
          class="action action-primary"
          :to="{
            path: '/',
            query: { lat: place.location.latitude, lng: place.location.longitude, z: 15 },
          }"
        >
          {{ siteText.directions.nearby }}
        </NuxtLink>
      </template>
      <template v-else>
        <button type="button" class="action action-primary" @click="directions">
          {{ siteText.directions.action }}
        </button>
        <a
          v-if="booking"
          class="action"
          :href="booking.url"
          target="_blank"
          rel="noopener"
          @click="trackEvent('booking_click', { placeId: place.publicId })"
        >
          {{ siteText.directions.booking }}
        </a>
      </template>
      <SiteSaveButton :place="place" />
      <SiteShareButton :path="path" :title="place.name" />
    </div>
    <dialog ref="dialog" class="sheet-dialog" aria-labelledby="directions-title">
      <h2 id="directions-title">{{ siteText.directions.title }}</h2>
      <div class="app-choices">
        <button v-for="app in apps" :key="app" type="button" class="action" @click="pick(app)">
          {{ siteText.directions.apps[app] }}
        </button>
      </div>
      <label class="check"
        ><input v-model="remember" type="checkbox" />{{ siteText.directions.remember }}</label
      >
      <button type="button" class="action" @click="dialog?.close()">
        {{ siteText.common.close }}
      </button>
    </dialog>
  </div>
</template>
