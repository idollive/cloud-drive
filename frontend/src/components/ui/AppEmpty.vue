<template>
  <div class="app-empty">
    <el-empty :description="description" :image-size="imageSize">
      <slot />
    </el-empty>
  </div>
</template>

<script setup>
defineProps({
  description: { type: String, default: '暂无内容' },
  imageSize: { type: Number, default: 72 }
})
</script>

<style scoped>
.app-empty {
  padding: var(--cd-space-5) 0;
}
</style>