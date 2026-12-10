<script setup lang="ts">
// 오류 알림. 서버가 준 문의 번호(traceId)가 있으면 함께 보여 준다(API 명세서 6장).
defineProps<{ message: string; traceId?: string | null }>()
</script>

<template>
  <div class="notice notice-error" role="alert">
    {{ message }}
    <small v-if="traceId">{{ loginMessages.common.traceId }}: {{ traceId }}</small>
  </div>
</template>
