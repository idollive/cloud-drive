<template>
  <figure class="cd-line-chart cd-chart-enter" :aria-label="ariaLabel">
    <div class="cd-line-chart__canvas">
      <svg
        v-if="hasData"
        class="cd-line-chart__svg"
        :viewBox="`0 0 ${WIDTH} ${height}`"
        role="img"
        :aria-label="ariaLabel"
        preserveAspectRatio="xMidYMid meet"
        @mousemove="onMove"
        @mouseleave="hoverIndex = null"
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
        <line
          v-if="hoverIndex !== null"
          class="cd-line-chart__guide"
          :x1="xOf(hoverIndex)"
          :x2="xOf(hoverIndex)"
          :y1="pad.top"
          :y2="pad.top + innerHeight"
        />
        <g v-for="(series, si) in visibleSeries" :key="series.name || si">
          <polygon
            v-if="series.values.some((v) => v > 0)"
            class="cd-line-chart__area"
            :points="areaPoints(series)"
            :style="{ fill: colorOf(series, series.visibleIndex ?? si) }"
            aria-hidden="true"
          />
          <polyline
            class="cd-line-chart__line"
            :points="linePoints(series)"
            :style="{ stroke: colorOf(series, series.visibleIndex ?? si) }"
            fill="none"
            pathLength="1"
            vector-effect="non-scaling-stroke"
          />
          <circle
            v-for="(value, i) in series.values"
            v-show="series.values.length <= 10 || i === series.values.length - 1"
            :key="i"
            class="cd-line-chart__dot"
            :class="{ 'is-interactive': interactive }"
            :cx="xOf(i)"
            :cy="yOf(value)"
            r="3"
            tabindex="0"
            role="img"
            :aria-label="`${labels[i]}，${series.name} ${formatValue(value)}`"
            :style="{ fill: colorOf(series, series.visibleIndex ?? si) }"
            @focus="hoverIndex = i"
            @blur="hoverIndex = null"
            @click="interactive && emit('point-click', { series: series.name, label: labels[i], value, index: i })"
            @keydown.enter="interactive && emit('point-click', { series: series.name, label: labels[i], value, index: i })"
            @keydown.space.prevent="interactive && emit('point-click', { series: series.name, label: labels[i], value, index: i })"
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

      <div v-if="hasData && hoverIndex !== null" class="cd-line-chart__tooltip" :style="tooltipStyle" role="status">
        <p class="cd-line-chart__tooltip-title">{{ labels[hoverIndex] }}</p>
        <ul>
          <li v-for="series in visibleSeries" :key="series.name">
            <span class="cd-line-chart__swatch" :style="{ background: colorOf(series, series.visibleIndex ?? 0) }" aria-hidden="true"></span>
            <span class="cd-line-chart__tooltip-name">{{ series.name }}</span>
            <strong>{{ formatValue(series.values[hoverIndex] || 0) }}</strong>
          </li>
        </ul>
      </div>
    </div>

    <figcaption v-if="series.length > 1" class="cd-line-chart__legend">
      <button
        v-for="(series, si) in series"
        :key="'l' + si"
        type="button"
        class="cd-line-chart__legend-item"
        :class="{ 'is-off': hiddenSeries.includes(si) }"
        :aria-pressed="!hiddenSeries.includes(si)"
        @click="toggleSeries(si)"
      >
        <span class="cd-line-chart__swatch" :style="{ background: colorOf(series, si) }" aria-hidden="true"></span>
        {{ series.name }}
      </button>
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
import { computed, ref } from 'vue'
import { CHART_NEUTRAL, TEAL_RAMP } from './palette'

const emit = defineEmits(['point-click'])

const props = defineProps({
  series: { type: Array, default: () => [] },
  labels: { type: Array, default: () => [] },
  height: { type: Number, default: 180 },
  valueFormatter: { type: Function, default: (value) => String(value) },
  ariaLabel: { type: String, default: '趋势图' },
  interactive: { type: Boolean, default: false }
})

const hiddenSeries = ref([])
const hoverIndex = ref(null)

const WIDTH = 720
const pad = { top: 12, right: 16, bottom: 26, left: 52 }
const palette = [TEAL_RAMP[0], TEAL_RAMP[2], TEAL_RAMP[3], CHART_NEUTRAL]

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

const visibleSeries = computed(() =>
  props.series
    .map((series, index) => ({ ...series, visibleIndex: index }))
    .filter((series) => !hiddenSeries.value.includes(series.visibleIndex))
)

const tooltipStyle = computed(() => {
  if (hoverIndex.value === null) return {}
  const percent = (xOf(hoverIndex.value) / WIDTH) * 100
  return { left: Math.min(84, Math.max(16, percent)) + '%' }
})

function toggleSeries(index) {
  hiddenSeries.value = hiddenSeries.value.includes(index)
    ? hiddenSeries.value.filter((item) => item !== index)
    : [...hiddenSeries.value, index]
}

function onMove(event) {
  const count = props.labels.length
  if (count === 0) return
  const rect = event.currentTarget.getBoundingClientRect()
  if (!rect.width) return
  const x = ((event.clientX - rect.left) / rect.width) * WIDTH
  if (count === 1) {
    hoverIndex.value = 0
    return
  }
  const raw = ((x - pad.left) / innerWidth) * (count - 1)
  hoverIndex.value = Math.max(0, Math.min(count - 1, Math.round(raw)))
}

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
  return series.color || palette[(series.visibleIndex ?? index) % palette.length]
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

.cd-line-chart__canvas {
  position: relative;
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

.cd-line-chart__guide {
  stroke: var(--cd-color-primary);
  stroke-width: 1;
  stroke-dasharray: 3 3;
  opacity: 0.45;
  pointer-events: none;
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
  cursor: default;
}

.cd-line-chart__dot.is-interactive {
  cursor: pointer;
}

.cd-line-chart__dot:focus {
  outline: none;
  stroke: var(--cd-color-primary);
  stroke-width: 2.5;
}

.cd-line-chart__tooltip {
  position: absolute;
  top: 4px;
  z-index: 2;
  min-width: 120px;
  padding: 6px 9px;
  color: var(--cd-color-ink);
  font-size: 12px;
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-sm);
  box-shadow: var(--cd-shadow-2);
  transform: translateX(-50%);
  pointer-events: none;
}

.cd-line-chart__tooltip-title {
  margin: 0 0 4px;
  color: var(--cd-color-ink-muted);
  font-family: var(--cd-font-mono);
  font-size: 11px;
}

.cd-line-chart__tooltip ul {
  display: grid;
  gap: 3px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.cd-line-chart__tooltip li {
  display: flex;
  align-items: center;
  gap: 6px;
}

.cd-line-chart__tooltip-name {
  flex: 1;
  color: var(--cd-color-ink-soft);
}

.cd-line-chart__tooltip strong {
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 12px;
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
  padding: 2px 0;
  color: inherit;
  font: inherit;
  background: none;
  border: 0;
  cursor: pointer;
  transition: opacity var(--cd-duration-fast) var(--cd-ease);
}

.cd-line-chart__legend-item.is-off {
  opacity: 0.45;
  text-decoration: line-through;
}

.cd-line-chart__legend-item:focus-visible {
  outline: 2px solid var(--cd-color-primary);
  outline-offset: 2px;
  border-radius: var(--cd-radius-sm);
}

.cd-line-chart__swatch {
  width: 10px;
  height: 10px;
  border-radius: 2px;
}

.cd-chart-enter .cd-line-chart__line {
  stroke-dasharray: 1;
  stroke-dashoffset: 1;
}

.cd-chart-enter.is-inview .cd-line-chart__line {
  animation: cd-line-draw 700ms var(--cd-ease) forwards;
}

.cd-chart-enter .cd-line-chart__area {
  opacity: 0;
}

.cd-chart-enter.is-inview .cd-line-chart__area {
  animation: cd-line-area-fade 600ms 120ms var(--cd-ease) forwards;
}

.cd-chart-enter .cd-line-chart__dot {
  opacity: 0;
}

.cd-chart-enter.is-inview .cd-line-chart__dot {
  animation: cd-line-dot-fade 300ms 260ms var(--cd-ease) forwards;
}

@keyframes cd-line-draw {
  to {
    stroke-dashoffset: 0;
  }
}

@keyframes cd-line-area-fade {
  to {
    opacity: 0.08;
  }
}

@keyframes cd-line-dot-fade {
  to {
    opacity: 1;
  }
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