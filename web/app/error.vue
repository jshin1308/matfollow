<script setup lang="ts">
import type { NuxtError } from '#app'

// PUB-12 오류·점검 화면. 없거나 숨긴 자원은 404, 점검 중은 503, 그 밖은 잠시 문제.
const props = defineProps<{ error: NuxtError }>()
const route = useRoute()
const status = computed(() => props.error.status ?? 500)
const title = computed(() =>
  status.value === 404
    ? siteText.error.notFoundTitle
    : status.value === 503
      ? siteText.error.maintenanceTitle
      : siteText.error.serverTitle,
)
const message = computed(() =>
  status.value === 404
    ? siteText.error.notFound
    : status.value === 503
      ? siteText.error.maintenance
      : siteText.error.server,
)
useSeoMeta({ title: () => `${title.value} | ${siteText.brand}`, robots: 'noindex' })
</script>

<template>
  <div class="site">
    <SiteHeader />
    <main class="page">
      <h1>{{ title }}</h1>
      <p class="lead">{{ message }}</p>
      <div class="action-row page-actions">
        <button type="button" class="action action-primary" @click="clearError({ redirect: '/' })">
          {{ siteText.common.home }}
        </button>
        <button
          v-if="status !== 404"
          type="button"
          class="action"
          @click="clearError({ redirect: route.fullPath })"
        >
          {{ siteText.common.retry }}
        </button>
      </div>
    </main>
    <SiteFooter />
  </div>
</template>
