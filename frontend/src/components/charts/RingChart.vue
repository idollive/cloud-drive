<template>
  <figure class="cd-ring-chart cd-chart-enter" :aria-label="ariaLabel">
    <div class="cd-ring-chart__visual" :style="{ width: size + 'px', height: size + 'px' }">
      <svg :viewBox="`0 0 ${VIEW} ${VIEW}`" role="img" :aria-label="ariaLabel">
        <circle
          class="cd-ring-chart__track"
          :cx="VIEW / 2"
          :cy="VIEW / 2"
          :r="radius"
          fill="none"
          :stroke-width="strokeWidth"
        />
        <circle
          class="cd-ring-chart__value"
          :cx="VIEW / 2"
          :cy="VIEW / 2"
          :r="radius"
          fill="none"
          :stroke-width="strokeWidth"
          :stroke-dasharray="circumference"
          :stroke-dashoffset="dashOffset"
          :style="{ stroke: toneColor, '--cd-ring-start': circumference, '--cd-ring-target': dashOffset }"
          stroke-linecap="round"
          transform="rotate(-90 80 80)"
        />
      </svg>
      <div class="cd-ring-chart__center">
        <strong class="cd-ring-chart__percent">{{ unlimited ? '不限' : displayPercent + '%' }}</strong>
        <span class="cd-ring-chart__caption">{{ caption }}</span>
      </div>
    </div>
    <figcaption v-if="label" class="cd-ring-chart__label">{{ label }}</figcaption>
    <details class="cd-chart-table">
      <summary>查看数据表</summary>
      <table>
        <tbody>
          <tr>
            <th scope="row">已用</th>
            <td>{{ usedText }}</td>
          </tr>
          <tr v-if="!unlimited">
            <th scope="row">总量</th>
            <td>{{ totalText }}</td>
          </tr>
          <tr v-if="!unlimited">
            <th scope="row">使用率</th>
            <td>{{ displayPercent }}%</td>
          </tr>
        </tbody>
      </table>
    </details>
  </figure>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  value: { type: Number, default: 0 },
  max: { type: Number, default: 0 },
  usedText: { type: String, default: '0 B' },
  totalText: { type: String, default: '0 B' },
  label: { type: String, default: '' },
  caption: { type: String, default: '' },
  size: { type: Number, default: 156 },
  unlimited: { type: Boolean, default: false },
  ariaLabel: { type: String, default: '容量环形图' }
})

const VIEW = 160
const strokeWidth = 14
const radius = (VIEW - strokeWidth) / 2
const circumference = 2 * Math.PI * radius

const percent = computed(() => {
  if (props.unlimited || props.max <= 0) return 0
  return Math.max(0, Math.min(100, Math.round((props.value / props.max) * 100)))
})

const dashOffset = computed(() => {
  if (props.unlimited) return 0
  return circumference * (1 - percent.value / 100)
})

const displayPercent = computed(() => {
  if (props.unlimited) return '不限'
  if (props.value > 0 && percent.value === 0) return '<1'
  return percent.value
})

const toneColor = computed(() => {
  if (props.unlimited) return 'var(--cd-color-ink-muted)'
  if (percent.value >= 90) return 'var(--cd-color-danger)'
  if (percent.value >= 80) return 'var(--cd-color-warning)'
  return 'var(--cd-color-primary)'
})
</script>

<style scoped>
.cd-ring-chart {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--cd-space-2);
  margin: 0;
}

.cd-ring-chart__visual {
  position: relative;
  display: grid;
  place-items: center;
}

.cd-ring-chart__visual svg {
  width: 100%;
  height: 100%;
}

.cd-ring-chart__track {
  stroke: var(--cd-color-surface-muted);
}

.cd-ring-chart__value {
  stroke-dashoffset: var(--cd-ring-start, 458);
  transition: stroke-dashoffset 700ms var(--cd-ease);
}

.cd-chart-enter.is-inview .cd-ring-chart__value {
  stroke-dashoffset: var(--cd-ring-target, 0);
}

.cd-ring-chart__center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 0 18px;
  text-align: center;
}

.cd-ring-chart__percent {
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 22px;
  font-weight: 600;
  line-height: 1.1;
}

.cd-ring-chart__caption {
  margin-top: 2px;
  color: var(--cd-color-ink-muted);
  font-size: 11px;
  line-height: 1.35;
}

.cd-ring-chart__label {
  color: var(--cd-color-ink-soft);
  font-size: 13px;
  text-align: center;
}

.cd-chart-table {
  font-size: 12px;
}

.cd-chart-table summary {
  cursor: pointer;
  color: var(--cd-color-primary);
  user-select: none;
}

.cd-chart-table table {
  margin-top: var(--cd-space-2);
  border-collapse: collapse;
}

.cd-chart-table th,
.cd-chart-table td {
  padding: 3px 10px;
  text-align: right;
  border-bottom: 1px solid var(--cd-color-border);
}

.cd-chart-table th {
  color: var(--cd-color-ink-muted);
  font-weight: 600;
  text-align: left;
}
</style>