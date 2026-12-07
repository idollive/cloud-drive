<template>
  <a class="skip-link" href="#main-content">跳到主要内容</a>
  <button
    type="button"
    class="theme-toggle"
    :aria-label="theme === 'dark' ? '切换到浅色模式' : '切换到深色模式'"
    :title="theme === 'dark' ? '切换到浅色模式' : '切换到深色模式'"
    @click="onToggle"
  >
    <el-icon>
      <Sunny v-if="theme === 'dark'" />
      <Moon v-else />
    </el-icon>
  </button>
  <router-view v-slot="{ Component }">
    <transition name="view" mode="out-in">
      <component :is="Component" />
    </transition>
  </router-view>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Moon, Sunny } from '@element-plus/icons-vue'
import { currentTheme, initTheme, toggleTheme } from './utils/theme'

const theme = ref('light')

onMounted(() => {
  initTheme()
  theme.value = currentTheme()
})

function onToggle() {
  theme.value = toggleTheme()
}
</script>

<style scoped>
.theme-toggle {
  position: fixed;
  right: 20px;
  bottom: 20px;
  z-index: 90;
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  color: var(--cd-color-ink-soft);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-pill);
  box-shadow: var(--cd-shadow-2);
  cursor: pointer;
  transition: color var(--cd-duration-fast) var(--cd-ease),
    border-color var(--cd-duration-fast) var(--cd-ease);
}

.theme-toggle:hover,
.theme-toggle:focus-visible {
  color: var(--cd-color-primary);
  border-color: var(--cd-color-primary);
}

@media (max-width: 600px) {
  .theme-toggle {
    right: 12px;
    bottom: 12px;
  }
}
</style>

<style>
/* 页面切换过渡：轻量淡入 + 轻微位移动效，兼顾流畅与响应速度。
   使用 mode="out-in" 避免新旧页面同时占位导致的布局抖动。 */
.view-enter-active {
  transition:
    opacity 200ms var(--cd-ease),
    transform 200ms var(--cd-ease);
  will-change: opacity, transform;
}

.view-leave-active {
  transition: opacity 120ms var(--cd-ease);
  will-change: opacity;
}

.view-enter-from {
  opacity: 0;
  transform: translateY(8px);
}

.view-leave-to {
  opacity: 0;
}

@media (prefers-reduced-motion: reduce) {
  .view-enter-active,
  .view-leave-active {
    transition-duration: 1ms !important;
  }

  .view-enter-from,
  .view-leave-to {
    transform: none !important;
  }
}
</style>