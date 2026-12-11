<script setup lang="ts">
// PUB-10 개인정보 요청 본인 확인(설계 문서 F-12). 링크를 연 것만으로 확인하지 않고 버튼을 눌러야 확인한다
// (메일 보안 검사기가 링크를 미리 열어 확인이 끝나 버리는 일을 막음).
definePageMeta({ layout: 'site' })
useSeoMeta({ title: `${siteText.verify.title} | ${siteText.brand}`, robots: 'noindex' })

const route = useRoute()
const token = computed(() => (typeof route.query.token === 'string' ? route.query.token : ''))
const state = ref<'ready' | 'checking' | 'done' | 'invalid' | 'failed'>('ready')

async function confirm() {
  state.value = 'checking'
  try {
    await $fetch(publicApi('/privacy-verifications'), {
      method: 'POST',
      body: { token: token.value },
    })
    state.value = 'done'
  } catch (error) {
    state.value = (error as { statusCode?: number }).statusCode === 400 ? 'invalid' : 'failed'
  }
}
</script>

<template>
  <main class="page">
    <h1>{{ siteText.verify.title }}</h1>
    <section class="section" aria-live="polite">
      <SiteStateNotice v-if="!token" :message="siteText.verify.missing" />
      <template v-else-if="state === 'ready' || state === 'checking'">
        <p>{{ siteText.verify.prompt }}</p>
        <button
          type="button"
          class="action action-primary"
          :disabled="state === 'checking'"
          @click="confirm"
        >
          {{ state === 'checking' ? siteText.verify.checking : siteText.verify.action }}
        </button>
      </template>
      <SiteStateNotice v-else-if="state === 'done'" :message="siteText.verify.done">
        <NuxtLink class="action action-primary" to="/">{{ siteText.common.home }}</NuxtLink>
      </SiteStateNotice>
      <SiteStateNotice v-else-if="state === 'invalid'" :message="siteText.verify.invalid">
        <NuxtLink
          class="action action-primary"
          :to="{ path: '/contact', query: { type: 'privacy_request' } }"
          >{{ siteText.verify.retryRequest }}</NuxtLink
        >
      </SiteStateNotice>
      <SiteStateNotice v-else :message="siteText.contact.failed">
        <button type="button" class="action" @click="confirm">{{ siteText.common.retry }}</button>
      </SiteStateNotice>
    </section>
  </main>
</template>
