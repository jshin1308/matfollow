<script setup lang="ts">
import type { PlaceSummary } from '~/utils/publicApi'

// 가 볼 곳에 저장(화면 설계서 2.1). 기기에만 저장하고, 저장·취소 뒤 되돌리기 토스트를 보인다.
const props = defineProps<{ place: Pick<PlaceSummary, 'publicId' | 'slug' | 'name'> }>()
const { find, add, remove, restore } = useSaved()
const { show } = useToast()

const isSaved = computed(() => Boolean(find(props.place.publicId)))

function toggle() {
  if (isSaved.value) {
    const removed = remove(props.place.publicId)
    show(siteText.save.removed, removed ? () => restore(removed) : undefined)
  } else if (add(props.place)) {
    trackEvent('save_place', { placeId: props.place.publicId, props: { saved: true } })
    show(siteText.save.added, () => remove(props.place.publicId))
  } else {
    show(siteText.save.full)
  }
}
</script>

<template>
  <button
    type="button"
    class="save-button"
    :aria-pressed="isSaved"
    :aria-label="`${isSaved ? siteText.save.remove : siteText.save.add}: ${place.name}`"
    @click="toggle"
  >
    <span aria-hidden="true">{{ isSaved ? '★' : '☆' }}</span>
  </button>
</template>
