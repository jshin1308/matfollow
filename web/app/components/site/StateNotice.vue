<script setup lang="ts">
// 빈 상태·오류 칸(화면 설계서 1.2). 한 줄 설명과 다음 행동.
defineProps<{ message: string; traceId?: string | null }>()
</script>

<template>
  <div class="state">
    <p>{{ message }}</p>
    <div class="action-row"><slot /></div>
    <small v-if="traceId">{{ siteText.common.traceId }}: {{ traceId }}</small>
  </div>
</template>
