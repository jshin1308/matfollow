<script setup lang="ts">
// 공유(화면 설계서 2.7, FR-SHARE-01·03). Web Share를 지원하면 기기 공유, 아니면 링크 복사. 공유 링크에는 ?from=share를 붙인다.
const props = defineProps<{ path: string; title: string }>()
const config = useRuntimeConfig()
const { show } = useToast()

async function share() {
  const url = new URL(props.path, config.public.siteUrl)
  url.searchParams.set('from', 'share')
  const link = url.toString()
  const place = /^\/p\/([0-9a-z]{10})/.exec(props.path)?.[1]
  if (typeof navigator.share === 'function') {
    try {
      await navigator.share({ title: props.title, url: link })
      trackEvent('share_click', { placeId: place, props: { method: 'web_share' } })
      return
    } catch (error) {
      if ((error as DOMException).name === 'AbortError') return
    }
  }
  try {
    await navigator.clipboard.writeText(link)
    trackEvent('share_click', { placeId: place, props: { method: 'copy' } })
    show(siteText.share.copied)
  } catch {
    show(siteText.share.failed)
  }
}
</script>

<template>
  <button type="button" class="action" @click="share">{{ siteText.share.action }}</button>
</template>
