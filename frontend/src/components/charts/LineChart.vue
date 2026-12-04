<template>
  <figure class="cd-line-chart" :aria-label="ariaLabel">
    <svg
      v-if="hasData"
      class="cd-line-chart__svg"
      :viewBox="`0 0 ${WIDTH} ${height}`"
      role="img"
      :aria-label="ariaLabel"
      preserveAspectRatio="xMidYMid meet"
    >
      <g class="cd-line-chart__grid" aria-hidden="true">
        <line
          v-for="line in gridLines"
          :key="line.key"
          :x1="pad.left"
          :x2="WIDTH - pad.right"
          :y1="line.y"
          :y2="line.y"
        />
      </g>
      <g class="cd-line-chart__y-axis" aria-hidden="true">
        <text
          v-for="line in gridLines"
          :key="'t' + line.key"
          :x="pad.left - 8"
          :y="line.y + 4"
          text-anchor="end"
        >
          {{ formatAxis(line.value) }}
        </text>
      </g>
      <g v-for="(series, si) in series" :key="series.name || si">
        <polygon
          v-if="series.values.some((v) => v > 0)"
          class="cd-line-chart__area"
          :points="areaPoints(series)"
          :style="{ fill: colorOf(series, si) }"
          aria-hidden="true"
        />
        <polyline
          class="cd-line-chart__line"
          :points="linePoints(series)"
          :style="{ stroke: colorOf(series, si) }"
          fill="none"
          vector-effect="non-scaling-stroke"
        />
        <circle
          v-for="(value, i) in series.values"
          v-show="series.values.length <= 10 || i === series.values.length - 1"
          :key="i"
          class="cd-line-chart__dot"
          :cx="xOf(i)"
          :cy="yOf(value)"
          r="3"
          :style="{ fill: colorOf(series, si) }"
        >
          <title>{{ labels[i] }}：{{ formatValue(value) }}</title>
        </circle>
      </g>
      <g class="cd-line-chart__x-axis" aria-hidden="true">
        <text
          v-for="index in tickIndexes"
          :key="index"
          :x="xOf(index)"
          :y="height - 6"
          text-anchor="middle"
        >
          {{ shortLabel(labels[index]) }}
        </text>
      </g>
    </svg>
    <p v-else class="cd-line-chart__empty">该时间段没有变化</p>

    <figcaption v-if="series.length > 1" class="cd-line-chart__legend">
      <span v-for="(series, si) in series" :key="'l' + si" class="cd-line-chart__legend-item">
        <span class="cd-line-chart__swatch" :style="{ background: colorOf(series, si) }" aria-hidden="true"></span>
        {{ series.name }}
      </span>
    </figcaption>

    <details v-if="hasData" class="cd-chart-table">
      <summary>查看数据表</summary>
      <div class="cd-chart-table__wrap">
        <table>
          <thead>
            <tr>
              <th scope="col">日期</th>
              <th v-for="(series, si) in series" :key="'th' + si" scope="col">{{ series.name }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(label, i) in labels" :key="label">
              <th scope="row">{{ label }}</th>
              <td v-for="(series, si) in series" :key="'td' + si">{{ formatValue(series.values[i] || 0) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </details>
  </figure>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  series: { type: Array, default: () => [] },
  labels: { type: Array, default: () => [] },
  height: { type: Number, default: 180 },
  valueFormatter: { type: Function, default: (value) => String(value) },
  ariaLabel: { type: String, default: '趋势图' }
})

const WIDTH = 720
const pad = { top: 12, right: 16, bottom: 26, left: 52 }
const palette = [
  'var(--cd-color-primary)',
  'var(--cd-color-success)',
  'var(--cd-color-warning)',
  'var(--cd-color-danger)',
  'var(--cd-color-ink-muted)'
]

const innerWidth = WIDTH - pad.left - pad.right
const innerHeight = computed(() => props.height - pad.top - pad.bottom)

const maxValue = computed(() => {
  const values = props.series.flatMap((series) => series.values || [])
  const max = Math.max(0, ...values)
  if (max <= 0) return 1
  const step = niceStep(max / 4)
  return step * 4
})

function niceStep(value) {
  if (!Number.isFinite(value) || value <= 0) return 1
  const exponent = Math.floor(Math.log10(value))
  const base = Math.pow(10, exponent)
  const normalized = value / base
  const nice = normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 2.5 ? 2.5 : normalized <= 5 ? 5 : 10
  return nice * base
}

const hasData = computed(() =>
  props.series.some((series) => (series.values || []).some((value) => Number(value) > 0))
)

const gridLines = computed(() =>
  [0, 0.25, 0.5, 0.75, 1].map((ratio, index) => ({
    key: index,
    y: pad.top + innerHeight.value * (1 - ratio),
    value: maxValue.value * ratio
  }))
)

const tickIndexes = computed(() => {
  const count = props.labels.length
  if (count <= 1) return count === 1 ? [0] : []
  const step = Math.max(1, Math.ceil(count / 6))
  const indexes = []
  for (let i = 0; i < count; i += step) indexes.push(i)
  if (indexes[indexes.length - 1] !== count - 1) indexes.push(count - 1)
  return indexes
})

function xOf(index) {
  const count = props.labels.length
  if (count <= 1) return pad.left + innerWidth / 2
  return pad.left + (index / (count - 1)) * innerWidth
}

function yOf(value) {
  const number = Number(value) || 0
  return pad.top + innerHeight.value * (1 - number / maxValue.value)
}

function linePoints(series) {
  return (series.values || []).map((value, index) => `${xOf(index)},${yOf(value)}`).join(' ')
}

function areaPoints(series) {
  const points = (series.values || []).map((value, index) => `${xOf(index)},${yOf(value)}`)
  const baseline = pad.top + innerHeight.value
  points.push(`${xOf((series.values || []).length - 1)},${baseline}`)
  points.push(`${xOf(0)},${baseline}`)
  return points.join(' ')
}

function colorOf(series, index) {
  return series.color || palette[index % palette.length]
}

function formatValue(value) {
  return props.valueFormatter(Number(value) || 0)
}

function formatAxis(value) {
  return props.valueFormatter(value)
}

function shortLabel(label) {
  if (!label) return ''
  const text = String(label)
  return text.length >= 10 ? text.slice(5) : text
}
</script>

<style scoped>
.cd-line-chart {
  margin: 0;
  min-width: 0;
}

.cd-line-chart__svg {
  display: block;
  width: 100%;
  height: auto;
  overflow: visible;
}

.cd-line-chart__grid line {
  stroke: var(--cd-color-border);
  stroke-width: 1;
  stroke-dasharray: 2 4;
}

.cd-line-chart__y-axis text,
.cd-line-chart__x-axis text {
  fill: var(--cd-color-ink-muted);
  font-family: var(--cd-font-mono);
  font-size: 11px;
}

.cd-line-chart__line {
  stroke-width: 2;
  stroke-linejoin: round;
  stroke-linecap: round;
}

.cd-line-chart__dot {
  stroke: var(--cd-color-surface);
  stroke-width: 1.5;
}

.cd-line-chart__legend {
  display: flex;
  flex-wrap: wrap;
  gap: var(--cd-space-3);
  margin-top: var(--cd-space-2);
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.cd-line-chart__legend-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.cd-line-chart__swatch {
  width: 10px;
  height: 10px;
  border-radius: 2px;
}

.cd-line-chart__empty {
  margin: 0;
  padding: var(--cd-space-5) 0;
  color: var(--cd-color-ink-muted);
  font-size: 13px;
  text-align: center;
  background: var(--cd-color-surface-muted);
  border-radius: var(--cd-radius-md);
}

.cd-chart-table {
  margin-top: var(--cd-space-2);
  font-size: 12px;
}

.cd-chart-table summary {
  cursor: pointer;
  color: var(--cd-color-primary);
  user-select: none;
}

.cd-chart-table__wrap {
  max-height: 220px;
  margin-top: var(--cd-space-2);
  overflow: auto;
}

.cd-chart-table table {
  width: 100%;
  border-collapse: collapse;
}

.cd-chart-table th,
.cd-chart-table td {
  padding: 4px 8px;
  text-align: right;
  border-bottom: 1px solid var(--cd-color-border);
}

.cd-chart-table th:first-child,
.cd-chart-table td:first-child {
  text-align: left;
}

.cd-chart-table thead th {
  color: var(--cd-color-ink-muted);
  font-weight: 600;
}
</style>