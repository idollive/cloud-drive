<template>
  <div class="app-skeleton" role="status" aria-busy="true" aria-label="正在加载内容">
    <span class="sr-only">正在加载内容</span>
    <div v-for="index in rows" :key="index" class="app-skeleton__row" :class="{ 'is-short': index === rows }" />
  </div>
</template>

<script setup>
defineProps({
  rows: { type: Number, default: 6 }
})
</script>

<style scoped>
.app-skeleton {
  display: grid;
  gap: 10px;
  padding: var(--cd-space-4) 0;
}

.app-skeleton__row {
  height: 38px;
  border-radius: var(--cd-radius-sm);
  background: var(--cd-color-surface-muted);
  animation: app-skeleton-pulse 1.4s var(--cd-ease) infinite alternate;
}

.app-skeleton__row.is-short {
  width: 62%;
}

@keyframes app-skeleton-pulse {
  from {
    opacity: 0.55;
  }
  to {
    opacity: 1;
  }
}
</style>