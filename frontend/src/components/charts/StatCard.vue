<template>
  <article class="cd-stat-card" :class="'is-' + tone">
    <span
      v-if="$slots.icon"
      class="cd-stat-card__icon cd-icon-enter"
      :style="{ '--cd-icon-delay': iconDelay + 'ms' }"
      aria-hidden="true"
    >
      <slot name="icon" />
    </span>
    <p class="cd-stat-card__label">{{ label }}</p>
    <p class="cd-stat-card__value">
      <AnimatedNumber
        v-if="numericValue !== null && valueFormatter"
        :value="numericValue"
        :formatter="valueFormatter"
      />
      <template v-else>{{ value }}<span v-if="unit" class="cd-stat-card__unit">{{ unit }}</span></template>
    </p>
    <p v-if="hint" class="cd-stat-card__hint">{{ hint }}</p>
    <slot />
  </article>
</template>

<script setup>
import AnimatedNumber from './AnimatedNumber.vue'

defineProps({
  label: { type: String, required: true },
  value: { type: [String, Number], default: '—' },
  numericValue: { type: Number, default: null },
  valueFormatter: { type: Function, default: null },
  unit: { type: String, default: '' },
  hint: { type: String, default: '' },
  tone: { type: String, default: 'default' },
  iconDelay: { type: Number, default: 0 }
})
</script>

<style scoped>
.cd-stat-card {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: var(--cd-space-4);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
  box-shadow: var(--cd-shadow-1);
}

.cd-stat-card__icon {
  position: absolute;
  top: var(--cd-space-3);
  right: var(--cd-space-3);
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  color: var(--cd-color-ink-muted);
  font-size: 17px;
  background: var(--cd-color-surface-muted);
  border-radius: var(--cd-radius-sm);
}

.cd-stat-card.is-primary .cd-stat-card__icon {
  color: var(--cd-color-primary);
  background: var(--cd-color-primary-soft);
}

.cd-stat-card.is-success .cd-stat-card__icon {
  color: var(--cd-color-success);
  background: var(--cd-color-success-soft);
}

.cd-stat-card.is-warning .cd-stat-card__icon {
  color: var(--cd-color-warning);
  background: var(--cd-color-warning-soft);
}

.cd-stat-card.is-danger .cd-stat-card__icon {
  color: var(--cd-color-danger);
  background: var(--cd-color-danger-soft);
}

.cd-stat-card__label {
  margin: 0;
  padding-right: 38px;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.cd-stat-card__value {
  margin: 0;
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 26px;
  font-weight: 650;
  line-height: 1.15;
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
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