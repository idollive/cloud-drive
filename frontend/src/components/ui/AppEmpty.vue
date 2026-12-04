<template>
  <div class="app-empty">
    <el-empty :description="description" :image-size="imageSize">
      <template #image>
        <EmptyArt :variant="art" :size="Math.round(imageSize * 1.35)" />
      </template>
      <slot />
    </el-empty>
  </div>
</template>

<script setup>
import EmptyArt from '../charts/EmptyArt.vue'

defineProps({
  description: { type: String, default: '暂无内容' },
  imageSize: { type: Number, default: 72 },
  art: { type: String, default: 'files' }
})
</script>

<style scoped>
.app-empty {
  padding: var(--cd-space-5) 0;
}
</style>