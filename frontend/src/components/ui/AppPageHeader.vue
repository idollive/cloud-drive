<template>
  <header class="cd-page-header app-page-header">
    <div class="app-page-header__left">
      <slot name="back" />
      <div>
        <h1 class="cd-page-title">{{ title }}</h1>
        <p v-if="subtitle" class="cd-page-subtitle">{{ subtitle }}</p>
      </div>
    </div>
    <div class="app-page-header__actions">
      <slot />
    </div>
  </header>
</template>

<script setup>
defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' }
})
</script>

<style scoped>
.app-page-header__left,
.app-page-header__actions {
  display: flex;
  align-items: center;
  gap: var(--cd-space-2);
}

.app-page-header__actions {
  justify-content: flex-end;
  flex-wrap: wrap;
}

@media (max-width: 600px) {
  .app-page-header {
    align-items: flex-start;
    flex-direction: column;
    padding-top: var(--cd-space-3);
    padding-bottom: var(--cd-space-3);
  }

  .app-page-header__actions {
    width: 100%;
  }
}
</style>