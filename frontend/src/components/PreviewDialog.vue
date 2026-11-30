<script setup>
import { computed, ref, watch } from 'vue'
import { getPreviewUrl } from '../api/file'
import { AppDialog, AppErrorState } from './ui'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  file: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})
const info = ref({})
const loading = ref(false)
const error = ref('')

const title = computed(() => (props.file?.name ? `在线预览 · ${props.file.name}` : '在线预览'))

const kind = computed(() => {
  const mime = info.value.mimeType || ''
  const name = (info.value.name || props.file?.name || '').toLowerCase()
  if (mime.startsWith('image/') || /\.(png|jpe?g|gif|webp)$/.test(name)) return 'image'
  if (mime.startsWith('video/') || /\.mp4$/.test(name)) return 'video'
  if (mime.startsWith('audio/') || /\.mp3$/.test(name)) return 'audio'
  return 'frame'
})

watch(
  () => [props.modelValue, props.file?.id],
  ([open]) => {
    if (open && props.file?.id) load()
  },
  { immediate: true }
)

async function load() {
  loading.value = true
  error.value = ''
  info.value = {}
  try {
    info.value = (await getPreviewUrl(props.file.id))?.data || {}
  } catch (e) {
    error.value = e?.message || '预览地址获取失败'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <AppDialog v-model="visible" :title="title" width="min(920px, calc(100vw - 32px))">
    <div v-if="loading" class="preview-state" role="status">正在加载预览…</div>
    <AppErrorState v-else-if="error" :message="error" @retry="load" />
    <div v-else-if="!info.previewable" class="preview-state">
      该文件类型暂不支持在线预览，请下载后查看。
    </div>
    <img v-else-if="kind === 'image'" :src="info.url" :alt="info.name" class="preview-image" />
    <video v-else-if="kind === 'video'" :src="info.url" controls class="preview-video" />
    <audio v-else-if="kind === 'audio'" :src="info.url" controls class="preview-audio" />
    <iframe v-else :src="info.url" :title="info.name || '在线预览'" class="preview-frame" />
  </AppDialog>
</template>

<style scoped>
.preview-state {
  padding: 48px 0;
  color: var(--cd-color-ink-muted);
  text-align: center;
}

.preview-image,
.preview-video,
.preview-frame {
  display: block;
  width: 100%;
  max-height: 70vh;
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
  object-fit: contain;
  background: var(--cd-color-surface-muted);
}

.preview-frame {
  min-height: 60vh;
}

.preview-audio {
  width: 100%;
  margin: 32px 0;
}
</style>