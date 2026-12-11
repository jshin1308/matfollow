<script setup lang="ts">
const { toasts, dismiss } = useToast()

function undo(id: number, action: () => void) {
  action()
  dismiss(id)
}
</script>

<template>
  <div class="toasts" aria-live="polite">
    <div v-for="toast in toasts" :key="toast.id" class="toast">
      <span>{{ toast.message }}</span>
      <button
        v-if="toast.undo"
        type="button"
        class="toast-action"
        @click="undo(toast.id, toast.undo)"
      >
        {{ siteText.common.undo }}
      </button>
      <button
        type="button"
        class="toast-close"
        :aria-label="siteText.common.close"
        @click="dismiss(toast.id)"
      >
        ×
      </button>
    </div>
  </div>
</template>
