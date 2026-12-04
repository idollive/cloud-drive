<template>
  <article class="cd-stat-card" :class="'is-' + tone">
    <p class="cd-stat-card__label">{{ label }}</p>
    <p class="cd-stat-card__value">
      {{ value }}<span v-if="unit" class="cd-stat-card__unit">{{ unit }}</span>
    </p>
    <p v-if="hint" class="cd-stat-card__hint">{{ hint }}</p>
    <slot />
  </article>
</template>

<script setup>
defineProps({
  label: { type: String, required: true },
  value: { type: [String, Number], default: '—' },
  unit: { type: String, default: '' },
  hint: { type: String, default: '' },
  tone: { type: String, default: 'default' }
})
</script>

<style scoped>
.cd-stat-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: var(--cd-space-4);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
  box-shadow: var(--cd-shadow-1);
}

.cd-stat-card__label {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.cd-stat-card__value {
  margin: 0;
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 24px;
  font-weight: 650;
  line-height: 1.15;
  overflow-wrap: anywhere;
}

.cd-stat-card__unit {
  margin-left: 4px;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
  font-weight: 400;
}

.cd-stat-card__hint {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 11px;
  line-height: 1.4;
}

.cd-stat-card.is-primary {
  border-top: 3px solid var(--cd-color-primary);
}

.cd-stat-card.is-success {
  border-top: 3px solid var(--cd-color-success);
}

.cd-stat-card.is-warning {
  border-top: 3px solid var(--cd-color-warning);
}

.cd-stat-card.is-danger {
  border-top: 3px solid var(--cd-color-danger);
}
</style>