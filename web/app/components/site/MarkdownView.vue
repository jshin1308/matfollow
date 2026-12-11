<script setup lang="ts">
const props = defineProps<{ source: string }>()
const Rendered = () => renderMarkdown(props.source)
</script>

<template>
  <div class="doc"><Rendered /></div>
</template>
