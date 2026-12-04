<template>
  <figure class="cd-bar-chart cd-chart-enter" :aria-label="ariaLabel">
    <template v-if="hasData && stacked">
      <div class="cd-bar-chart__stack" role="img" :aria-label="ariaLabel">
        <span
          v-for="(item, index) in items"
          :key="'seg' + index"
          class="cd-bar-chart__segment cd-bar-chart__interactive"
          tabindex="0"
          role="button"
          :style="{
            width: (item.ratio || 0) + '%',
            minWidth: item.ratio > 0 ? '2px' : '0',
            background: colorOf(item, index),
            '--cd-bar-delay': index * 40 + 'ms'
          }"
          :title="`${item.label}：${item.ratio || 0}%`"
          :aria-label="`${item.label}：${formatValue(item.value)}，占比 ${item.ratio || 0}%`"
          @mouseenter="showTip($event, item)"
          @mousemove="moveTip"
          @mouseleave="hideTip"
          @focus="showTipFor(item)"
          @blur="hideTip"
          @click="emit('item-click', item)"
          @keydown.enter="emit('item-click', item)"
          @keydown.space.prevent="emit('item-click', item)"
        ></span>
      </div>
      <ul class="cd-bar-chart__legend">
        <li v-for="(item, index) in items" :key="'leg' + index">
          <span class="cd-bar-chart__swatch" :style="{ background: colorOf(item, index) }" aria-hidden="true"></span>
          <span class="cd-bar-chart__legend-label">{{ item.label }}</span>
          <span class="cd-bar-chart__legend-value">{{ formatValue(item.value) }} · {{ item.ratio || 0 }}%</span>
        </li>
      </ul>
    </template>

    <template v-else-if="hasData && orientation === 'vertical'">
      <div class="cd-bar-chart__columns" :style="{ height: height + 'px' }" role="img" :aria-label="ariaLabel">
        <div v-for="(item, index) in items" :key="'col' + index" class="cd-bar-chart__column">
          <span class="cd-bar-chart__column-track">
            <span
              class="cd-bar-chart__column-fill cd-bar-chart__interactive"
              :class="{ 'is-empty': !Number(item.value) }"
              :style="{
                height: percentOf(item) + '%',
                background: colorOf(item, index),
                '--cd-bar-delay': index * 50 + 'ms'
              }"
              tabindex="0"
              role="button"
              :title="`${item.label}：${formatValue(item.value)}`"
              :aria-label="`${item.label}：${formatValue(item.value)}`"
              @mouseenter="showTip($event, item)"
              @mousemove="moveTip"
              @mouseleave="hideTip"
              @focus="showTipFor(item)"
              @blur="hideTip"
              @click="emit('item-click', item)"
              @keydown.enter="emit('item-click', item)"
              @keydown.space.prevent="emit('item-click', item)"
            ></span>
          </span>
          <span class="cd-bar-chart__column-label">{{ shortLabel(item.label) }}</span>
        </div>
      </div>
    </template>

    <template v-else-if="hasData">
      <ol class="cd-bar-chart__rows">
        <li
          v-for="(item, index) in items"
          :key="'row' + index"
          class="cd-bar-chart__row cd-bar-chart__interactive"
          tabindex="0"
          role="button"
          :aria-label="`${item.label}：${formatValue(item.value)}`"
          @mouseenter="showTip($event, item)"
          @mousemove="moveTip"
          @mouseleave="hideTip"
          @focus="showTipFor(item)"
          @blur="hideTip"
          @click="emit('item-click', item)"
          @keydown.enter="emit('item-click', item)"
          @keydown.space.prevent="emit('item-click', item)"
        >
          <span class="cd-bar-chart__rank" aria-hidden="true">{{ index + 1 }}</span>
          <span class="cd-bar-chart__row-main">
            <span class="cd-bar-chart__row-head">
              <span class="cd-bar-chart__row-label" :title="item.detail || item.label">{{ item.label }}</span>
              <span class="cd-bar-chart__row-value">{{ formatValue(item.value) }}</span>
            </span>
            <span class="cd-bar-chart__track" aria-hidden="true">
              <span
                class="cd-bar-chart__fill"
                :style="{
                  width: percentOf(item) + '%',
                  background: colorOf(item, index),
                  '--cd-bar-delay': index * 50 + 'ms'
                }"
              ></span>
            </span>
            <span v-if="item.detail" class="cd-bar-chart__row-detail">{{ item.detail }}</span>
          </span>
        </li>
      </ol>
    </template>

    <p v-else class="cd-bar-chart__empty">{{ emptyText }}</p>

    <div v-if="tip" class="cd-bar-chart__tooltip" :style="tipStyle" role="status">
      <strong>{{ tip.label }}</strong>
      <span>
        {{ formatValue(tip.value) }}<template v-if="stacked"> · {{ tip.ratio || 0 }}%</template>
      </span>
      <small v-if="tip.detail">{{ tip.detail }}</small>
    </div>

    <details v-if="hasData" class="cd-chart-table">
      <summary>查看数据表</summary>
      <div class="cd-chart-table__wrap">
        <table>
          <thead>
            <tr>
              <th scope="col">名称</th>
              <th scope="col">数值</th>
              <th v-if="stacked" scope="col">占比</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(item, index) in items" :key="'td' + index">
              <th scope="row">{{ item.label }}</th>
              <td>{{ formatValue(item.value) }}</td>
              <td v-if="stacked">{{ item.ratio || 0 }}%</td>
            </tr>
          </tbody>
        </table>
      </div>
    </details>
  </figure>
</template>

<script setup>
import { computed, ref } from 'vue'
import { CHART_NEUTRAL, CHART_SUBTLE, TEAL_RAMP } from './palette'

const emit = defineEmits(['item-click'])

const props = defineProps({
  items: { type: Array, default: () => [] },
  orientation: { type: String, default: 'horizontal' },
  stacked: { type: Boolean, default: false },
  height: { type: Number, default: 180 },
  valueFormatter: { type: Function, default: (value) => String(value) },
  ariaLabel: { type: String, default: '条形图' },
  emptyText: { type: String, default: '暂无可分类的数据' }
})

const palette = [...TEAL_RAMP, CHART_NEUTRAL, CHART_SUBTLE]
const tip = ref(null)
const tipPos = ref({ x: 12, y: 12 })
const tipStyle = computed(() => ({ left: tipPos.value.x + 'px', top: tipPos.value.y + 'px' }))

function showTip(event, item) {
  tip.value = item
  moveTip(event)
}

function moveTip(event) {
  const root = event.currentTarget?.closest?.('.cd-bar-chart')
  if (!root) return
  const rect = root.getBoundingClientRect()
  tipPos.value = {
    x: Math.max(8, Math.min(rect.width - 200, event.clientX - rect.left + 12)),
    y: Math.max(8, event.clientY - rect.top + 12)
  }
}

function showTipFor(item) {
  tip.value = item
  tipPos.value = { x: 12, y: 12 }
}

function hideTip() {
  tip.value = null
}

const hasData = computed(() => props.items.some((item) => Number(item.value) > 0))
const maxValue = computed(() => {
  const max = Math.max(0, ...props.items.map((item) => Number(item.value) || 0))
  return max > 0 ? max : 1
})

function percentOf(item) {
  const value = Number(item.value) || 0
  return Math.max(value > 0 ? 2 : 0, Math.round((value / maxValue.value) * 100))
}

function colorOf(item, index) {
  return item.color || palette[index % palette.length]
}

function formatValue(value) {
  return props.valueFormatter(Number(value) || 0)
}

function shortLabel(label) {
  if (!label) return ''
  const text = String(label)
  // 日期轴压缩为 MM-DD；分档名称等业务标签保持完整，避免被截成 "0MB" / "1GB"。
  return /^\d{4}-\d{2}-\d{2}$/.test(text) ? text.slice(5) : text
}
</script>

<style scoped>
.cd-bar-chart {
  position: relative;
  margin: 0;
  min-width: 0;
}

.cd-bar-chart__interactive {
  cursor: pointer;
}

.cd-bar-chart__interactive:focus-visible {
  outline: 2px solid var(--cd-color-primary);
  outline-offset: 2px;
}

.cd-bar-chart__tooltip {
  position: absolute;
  z-index: 3;
  display: grid;
  gap: 2px;
  min-width: 120px;
  max-width: 220px;
  padding: 6px 9px;
  color: var(--cd-color-ink);
  font-size: 12px;
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-sm);
  box-shadow: var(--cd-shadow-2);
  pointer-events: none;
}

.cd-bar-chart__tooltip strong {
  color: var(--cd-color-ink-soft);
  font-size: 12px;
  font-weight: 600;
}

.cd-bar-chart__tooltip span {
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 12px;
}

.cd-bar-chart__tooltip small {
  color: var(--cd-color-ink-muted);
  font-size: 11px;
}

.cd-chart-enter .cd-bar-chart__fill,
.cd-chart-enter .cd-bar-chart__segment {
  transform: scaleX(0);
  transform-origin: left center;
}

.cd-chart-enter.is-inview .cd-bar-chart__fill,
.cd-chart-enter.is-inview .cd-bar-chart__segment {
  animation: cd-bar-grow-x 500ms var(--cd-ease) forwards;
  animation-delay: var(--cd-bar-delay, 0ms);
}

.cd-chart-enter .cd-bar-chart__column-fill {
  transform: scaleY(0);
  transform-origin: bottom center;
}

.cd-chart-enter.is-inview .cd-bar-chart__column-fill {
  animation: cd-bar-grow-y 500ms var(--cd-ease) forwards;
  animation-delay: var(--cd-bar-delay, 0ms);
}

@keyframes cd-bar-grow-x {
  to {
    transform: scaleX(1);
  }
}

@keyframes cd-bar-grow-y {
  to {
    transform: scaleY(1);
  }
}

.cd-bar-chart__stack {
  display: flex;
  height: 18px;
  overflow: hidden;
  background: var(--cd-color-surface-muted);
  border-radius: var(--cd-radius-pill);
}

.cd-bar-chart__segment {
  min-width: 2px;
  transition: width var(--cd-duration-base) var(--cd-ease);
}

.cd-bar-chart__legend {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 6px var(--cd-space-4);
  margin: var(--cd-space-3) 0 0;
  padding: 0;
  list-style: none;
}

.cd-bar-chart__legend li {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  font-size: 12px;
}

.cd-bar-chart__swatch {
  width: 10px;
  height: 10px;
  flex: 0 0 10px;
  border-radius: 2px;
}

.cd-bar-chart__legend-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  color: var(--cd-color-ink-soft);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cd-bar-chart__legend-value {
  color: var(--cd-color-ink-muted);
  font-family: var(--cd-font-mono);
}

.cd-bar-chart__columns {
  display: flex;
  align-items: flex-end;
  gap: var(--cd-space-2);
  padding-top: var(--cd-space-2);
  border-bottom: 1px solid var(--cd-color-border);
}

.cd-bar-chart__column {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  height: 100%;
  min-width: 0;
}

.cd-bar-chart__column-track {
  display: flex;
  align-items: flex-end;
  width: 100%;
  flex: 1;
}

.cd-bar-chart__column-fill {
  width: 100%;
  min-height: 2px;
  border-radius: var(--cd-radius-sm) var(--cd-radius-sm) 0 0;
  transition: height var(--cd-duration-base) var(--cd-ease);
}

.cd-bar-chart__column-fill.is-empty {
  min-height: 0;
}

.cd-bar-chart__column-label {
  margin-top: 6px;
  color: var(--cd-color-ink-muted);
  font-family: var(--cd-font-mono);
  font-size: 11px;
}

.cd-bar-chart__rows {
  display: grid;
  gap: var(--cd-space-3);
  margin: 0;
  padding: 0;
  list-style: none;
}

.cd-bar-chart__row {
  display: flex;
  gap: var(--cd-space-2);
  align-items: flex-start;
}

.cd-bar-chart__rank {
  width: 18px;
  flex: 0 0 18px;
  color: var(--cd-color-ink-muted);
  font-family: var(--cd-font-mono);
  font-size: 11px;
  line-height: 1.6;
  text-align: right;
}

.cd-bar-chart__row-main {
  flex: 1;
  min-width: 0;
}

.cd-bar-chart__row-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--cd-space-2);
}

.cd-bar-chart__row-label {
  overflow: hidden;
  color: var(--cd-color-ink-soft);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cd-bar-chart__row-value {
  flex: 0 0 auto;
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 12px;
}

.cd-bar-chart__track {
  display: block;
  height: 6px;
  margin-top: 4px;
  overflow: hidden;
  background: var(--cd-color-surface-muted);
  border-radius: var(--cd-radius-pill);
}

.cd-bar-chart__fill {
  display: block;
  height: 100%;
  border-radius: inherit;
  transition: width var(--cd-duration-base) var(--cd-ease);
}

.cd-bar-chart__row-detail {
  display: block;
  margin-top: 2px;
  overflow: hidden;
  color: var(--cd-color-ink-muted);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cd-bar-chart__empty {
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