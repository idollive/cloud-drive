<template>
  <div class="cd-table-scroll" :class="{ 'cd-table-scroll--wide': wide }">
    <el-table ref="tableRef" v-bind="$attrs">
      <slot />
    </el-table>
  </div>
</template>

<script setup>
import { ref } from 'vue'

defineOptions({ inheritAttrs: false })

defineProps({
  wide: { type: Boolean, default: false }
})

const tableRef = ref(null)

defineExpose({
  clearSelection: () => tableRef.value?.clearSelection(),
  toggleRowSelection: (...args) => tableRef.value?.toggleRowSelection(...args)
})
</script>