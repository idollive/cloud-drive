<template>
  <div class="app-error" role="alert">
    <div class="app-error__mark" aria-hidden="true">!</div>
    <div class="app-error__body">
      <p class="app-error__title">{{ title }}</p>
      <p class="app-error__message">{{ message }}</p>
    </div>
    <el-button type="primary" plain @click="$emit('retry')">{{ retryText }}</el-button>
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, default: '加载失败' },
  message: { type: String, default: '请检查网络后重试。' },
  retryText: { type: String, default: '重试' }
})

defineEmits(['retry'])
</script>

<style scoped>
.app-error {
  display: flex;
  align-items: center;
  gap: var(--cd-space-3);
  padding: var(--cd-space-3) var(--cd-space-4);
  color: var(--cd-color-ink);
  background: var(--cd-color-danger-soft);
  border: 1px solid #f3c7c2;
  border-radius: var(--cd-radius-md);
}

.app-error__mark {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  flex: 0 0 24px;
  color: var(--cd-color-danger);
  font-weight: 700;
  border: 1px solid currentColor;
  border-radius: 50%;
}

.app-error__body {
  flex: 1;
  min-width: 0;
}

.app-error__title {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
}

.app-error__message {
  margin: 2px 0 0;
  color: var(--cd-color-ink-soft);
  font-size: 12px;
}
</style>