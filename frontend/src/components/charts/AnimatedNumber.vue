<template>
  <span class="cd-animated-number">{{ display }}</span>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  value: { type: Number, default: 0 },
  formatter: { type: Function, default: (value) => String(value) },
  duration: { type: Number, default: 400 }
})

const display = ref(formatValue(0))
let frame = 0
let current = 0

function formatValue(value) {
  return props.formatter(Math.round(value))
}

function animateTo(target) {
  cancelAnimationFrame(frame)
  const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  if (reduceMotion || props.duration <= 0) {
    current = target
    display.value = formatValue(target)
    return
  }
  const start = current
  const delta = target - start
  const startedAt = performance.now()
  const step = (now) => {
    const progress = Math.min(1, (now - startedAt) / props.duration)
    const eased = 1 - Math.pow(1 - progress, 3)
    current = start + delta * eased
    display.value = formatValue(current)
    if (progress < 1) {
      frame = requestAnimationFrame(step)
    }
  }
  frame = requestAnimationFrame(step)
}

onMounted(() => animateTo(Number(props.value) || 0))
watch(
  () => props.value,
  (value) => animateTo(Number(value) || 0)
)
onBeforeUnmount(() => cancelAnimationFrame(frame))
</script>

<style scoped>
.cd-animated-number {
  font-variant-numeric: tabular-nums;
}
</style>