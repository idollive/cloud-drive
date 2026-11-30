<template>
  <div class="cd-table-scroll" :class="{ 'cd-table-scroll--wide': wide }">
    <el-table v-bind="$attrs">
      <slot />
    </el-table>
  </div>
</template>

<script setup>
defineOptions({ inheritAttrs: false })

defineProps({
  wide: { type: Boolean, default: false }
})
</script>