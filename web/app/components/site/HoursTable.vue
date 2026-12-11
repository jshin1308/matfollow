<script setup lang="ts">
import type { OpeningHour } from '~/utils/publicApi'

// 영업시간(FR-PLACE-05): 오늘 요일부터 7일, 자정 넘김은 "(다음 날)", 메모는 표 아래.
// 영업 중 표시는 지금 시각에 따라 바뀌므로 화면이 붙은 뒤에만 그린다(서버·캐시 HTML과 어긋나지 않게).
const props = defineProps<{ hours: OpeningHour[]; timezone: string }>()

const now = ref<Date | null>(null)
onMounted(() => (now.value = new Date()))

const rows = computed(() => weekRows(props.hours, props.timezone, now.value ?? undefined))
const state = computed(() => (now.value ? openState(props.hours, props.timezone, now.value) : null))
const memos = computed(() => hourMemos(props.hours))
</script>

<template>
  <div>
    <p v-if="state" class="open-state" :data-kind="state.kind">
      <template v-if="state.kind === 'open'">{{ siteText.place.open(state.until) }}</template>
      <template v-else-if="state.kind === 'soon'">{{
        siteText.place.soon(state.opensAt)
      }}</template>
      <template v-else>{{ siteText.place.closedNow }}</template>
    </p>
    <table class="hours">
      <tbody>
        <tr v-for="row in rows" :key="row.weekday" :data-today="row.today">
          <th scope="row">
            {{ row.label }}<template v-if="row.today && now">({{ siteText.place.today }})</template>
          </th>
          <td>{{ row.text }}</td>
        </tr>
      </tbody>
    </table>
    <p v-for="memo in memos" :key="memo" class="meta">{{ memo }}</p>
  </div>
</template>
