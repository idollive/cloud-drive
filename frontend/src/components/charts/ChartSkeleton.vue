<template>
  <div class="cd-chart-skeleton" :class="'is-' + variant" role="status" aria-busy="true" :style="{ minHeight: height + 'px' }">
    <span class="sr-only">正在加载图表</span>
    <template v-if="variant === 'chart'">
      <div class="cd-chart-skeleton__plot">
        <span v-for="index in 5" :key="index" class="cd-chart-skeleton__bar" :style="{ height: heights[index - 1] + '%' }" />
      </div>
      <div class="cd-chart-skeleton__axis">
        <span v-for="index in 5" :key="index" class="cd-chart-skeleton__tick" />
      </div>
    </template>
    <template v-else>
      <span v-for="index in rows" :key="index" class="cd-chart-skeleton__row" :class="{ 'is-short': index === rows }" />
    </template>
  </div>
</template>

<script setup>
defineProps({
  variant: { type: String, default: 'chart' },
  height: { type: Number, default: 220 },
  rows: { type: Number, default: 5 }
})

const heights = [42, 68, 36, 84, 52]
</script>

<style scoped>
.cd-chart-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--cd-space-3);
  padding: var(--cd-space-3) 0;
}

.cd-chart-skeleton__plot {
  display: flex;
  align-items: flex-end;
  gap: var(--cd-space-3);
  flex: 1;
  min-height: 140px;
  padding: 0 var(--cd-space-2);
  border-bottom: 1px solid var(--cd-color-border);
}

.cd-chart-skeleton__bar,
.cd-chart-skeleton__row,
.cd-chart-skeleton__tick {
  display: block;
  background: linear-gradient(
    90deg,
    var(--cd-color-surface-muted) 0%,
    var(--cd-color-surface-strong) 50%,
    var(--cd-color-surface-muted) 100%
  );
  background-size: 220% 100%;
  border-radius: var(--cd-radius-sm);
  animation: cd-skeleton-shimmer 1.4s var(--cd-ease) infinite;
}

.cd-chart-skeleton__bar {
  flex: 1;
  min-width: 8px;
}

.cd-chart-skeleton__axis {
  display: flex;
  justify-content: space-between;
  padding: 0 var(--cd-space-2);
}

.cd-chart-skeleton__tick {
  width: 36px;
  height: 8px;
  opacity: 0.7;
}

.cd-chart-skeleton__row {
  height: 38px;
}

.cd-chart-skeleton__row.is-short {
  width: 62%;
}

@keyframes cd-skeleton-shimmer {
  from {
    background-position: 120% 0;
  }

  to {
    background-position: -120% 0;
  }
}
</style>