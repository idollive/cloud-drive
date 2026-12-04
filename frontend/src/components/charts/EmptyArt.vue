<template>
  <svg
    class="cd-empty-art"
    :class="'is-' + variant"
    :width="size"
    :height="Math.round(size * 0.75)"
    viewBox="0 0 160 120"
    fill="none"
    stroke="currentColor"
    stroke-width="1.6"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <template v-if="variant === 'files'">
      <rect x="38" y="30" width="60" height="72" rx="8" />
      <rect x="50" y="20" width="60" height="72" rx="8" opacity="0.55" />
      <path d="M58 52h34M58 64h24M58 76h30" />
      <path d="M108 92c10-2 18-9 20-19" opacity="0.5" />
      <circle cx="128" cy="73" r="3" fill="currentColor" stroke="none" />
    </template>

    <template v-else-if="variant === 'shares'">
      <circle cx="52" cy="60" r="17" />
      <circle cx="108" cy="38" r="12" opacity="0.6" />
      <circle cx="108" cy="86" r="12" opacity="0.6" />
      <path d="M68 53l28-9M68 67l28 9" />
      <path d="M45 60h14" opacity="0.5" />
      <circle cx="52" cy="60" r="4" fill="currentColor" stroke="none" />
    </template>

    <template v-else-if="variant === 'search'">
      <circle cx="68" cy="54" r="24" />
      <path d="M86 72l20 20" />
      <path d="M56 54h24M68 42v24" opacity="0.45" />
      <circle cx="118" cy="34" r="2.5" fill="currentColor" stroke="none" opacity="0.6" />
      <circle cx="126" cy="52" r="1.8" fill="currentColor" stroke="none" opacity="0.4" />
      <circle cx="112" cy="66" r="1.8" fill="currentColor" stroke="none" opacity="0.4" />
    </template>

    <template v-else>
      <path d="M28 92h104" opacity="0.4" />
      <path d="M40 92V54M68 92V38M96 92V66M124 92V48" />
      <path d="M34 46l24-16 22 20 28-14 20 10" opacity="0.6" />
      <circle cx="124" cy="46" r="3" fill="currentColor" stroke="none" />
    </template>
  </svg>
</template>

<script setup>
defineProps({
  variant: { type: String, default: 'files' },
  size: { type: Number, default: 144 }
})
</script>

<style scoped>
.cd-empty-art {
  display: block;
  color: var(--cd-chart-ramp-2);
  opacity: 0.9;
}
</style>