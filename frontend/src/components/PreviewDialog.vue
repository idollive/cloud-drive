<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { FullScreen } from '@element-plus/icons-vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import { renderAsync } from 'docx-preview'
import { getPreviewContent, getPreviewUrl } from '../api/file'
import { parseCsv } from '../utils/csv'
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
const textContent = ref('')
const markdownHtml = ref('')
const docxEl = ref(null)
const renderingDocx = ref(false)
const docxError = ref('')
const fullscreen = ref(false)

// CSV 表格预览：大文件只渲染前 N 行，避免 DOM 过大卡顿
const CSV_MAX_ROWS = 500
const csvRows = ref([])
const csvTotalRows = ref(0)

const IMAGE_EXT = ['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp', 'svg', 'avif']

const fileName = computed(() => (info.value.name || props.file?.name || '').toLowerCase())
const ext = computed(() => {
  const match = fileName.value.match(/\.([a-z0-9]+)$/)
  return match ? match[1] : ''
})
const title = computed(() => (props.file?.name ? `在线预览 · ${props.file.name}` : '在线预览'))

const kind = computed(() => {
  const mime = (info.value.mimeType || '').toLowerCase()
  if (mime.startsWith('image/') || IMAGE_EXT.includes(ext.value)) return 'image'
  if (mime.startsWith('video/') || ext.value === 'mp4') return 'video'
  if (mime.startsWith('audio/') || ext.value === 'mp3') return 'audio'
  if (mime === 'application/pdf' || ext.value === 'pdf') return 'pdf'
  if (mime === 'text/markdown' || ext.value === 'md') return 'markdown'
  if (ext.value === 'docx') return 'docx'
  if (ext.value === 'csv') return 'csv'
  if (mime.startsWith('text/') || ['txt', 'log'].includes(ext.value)) return 'text'
  return 'unsupported'
})

const unsupportedText = computed(() =>
  ext.value === 'doc'
    ? '旧版 .doc 暂不支持在线预览，请下载后查看（可另存为 .docx 后预览）。'
    : '该文件类型暂不支持在线预览，请下载后查看。'
)

watch(
  () => [props.modelValue, props.file?.id],
  ([open]) => {
    if (open && props.file?.id) load()
    if (!open) fullscreen.value = false
  },
  { immediate: true }
)

function toggleFullscreen() {
  fullscreen.value = !fullscreen.value
}

async function load() {
  loading.value = true
  error.value = ''
  info.value = {}
  textContent.value = ''
  markdownHtml.value = ''
  docxError.value = ''
  csvRows.value = []
  csvTotalRows.value = 0
  try {
    info.value = (await getPreviewUrl(props.file.id))?.data || {}
    if (!info.value.previewable) return
    const currentKind = kind.value
    if (currentKind === 'markdown' || currentKind === 'text' || currentKind === 'csv') {
      const buffer = await getPreviewContent(props.file.id, { params: { t: Date.now() } })
      const text = new TextDecoder('utf-8').decode(buffer)
      if (currentKind === 'markdown') {
        markdownHtml.value = DOMPurify.sanitize(marked.parse(text))
      } else if (currentKind === 'csv') {
        const rows = parseCsv(text)
        csvTotalRows.value = rows.length
        csvRows.value = rows.slice(0, CSV_MAX_ROWS)
      } else {
        textContent.value = text
      }
    } else if (currentKind === 'docx') {
      const buffer = await getPreviewContent(props.file.id, { params: { t: Date.now() } })
      loading.value = false
      await nextTick()
      await renderDocx(buffer)
    }
  } catch (e) {
    error.value = e?.message || '预览加载失败'
  } finally {
    loading.value = false
  }
}

async function renderDocx(buffer) {
  if (!docxEl.value) return
  renderingDocx.value = true
  docxError.value = ''
  docxEl.value.innerHTML = ''
  try {
    await renderAsync(buffer, docxEl.value, null, {
      className: 'docx',
      inWrapper: true,
      ignoreWidth: false,
      ignoreHeight: false,
      breakPages: true,
      useBase64URL: true
    })
  } catch {
    docxError.value = 'Word 文档渲染失败，请下载后查看。'
  } finally {
    renderingDocx.value = false
  }
}
</script>

<template>
  <AppDialog v-model="visible" :title="title" :fullscreen="fullscreen" width="min(960px, calc(100vw - 32px))">
    <div class="preview-root" :class="{ 'is-fullscreen': fullscreen }">
      <div class="preview-toolbar">
        <el-button
          size="small"
          :icon="FullScreen"
          :aria-pressed="fullscreen"
          :title="fullscreen ? '退出全屏' : '全屏预览'"
          @click="toggleFullscreen"
        >
          {{ fullscreen ? '退出全屏' : '全屏' }}
        </el-button>
      </div>
      <div v-if="loading" class="preview-state" role="status">正在加载预览…</div>
      <AppErrorState v-else-if="error" :message="error" @retry="load" />
      <div v-else-if="!info.previewable || kind === 'unsupported'" class="preview-state">
        {{ unsupportedText }}
      </div>
      <img v-else-if="kind === 'image'" :src="info.url" :alt="info.name" class="preview-image" />
      <video v-else-if="kind === 'video'" :src="info.url" controls class="preview-video" />
      <audio v-else-if="kind === 'audio'" :src="info.url" controls class="preview-audio" />
      <iframe v-else-if="kind === 'pdf'" :src="info.url" :title="info.name || 'PDF 预览'" class="preview-frame" />
      <div v-else-if="kind === 'markdown'" class="markdown-body" v-html="markdownHtml" />
      <div v-else-if="kind === 'csv'" class="csv-wrap">
        <div v-if="csvRows.length" class="csv-scroll">
          <table class="csv-table">
            <thead>
              <tr>
                <th v-for="(cell, i) in csvRows[0]" :key="'h' + i">{{ cell }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, ri) in csvRows.slice(1)" :key="ri">
                <td v-for="(cell, ci) in row" :key="ci">{{ cell }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="preview-state">文件为空或无有效数据行</div>
        <div v-if="csvTotalRows > CSV_MAX_ROWS" class="csv-truncated">
          仅展示前 {{ CSV_MAX_ROWS }} 行（共 {{ csvTotalRows }} 行），完整内容请下载查看
        </div>
      </div>
      <pre v-else-if="kind === 'text'" class="preview-text">{{ textContent }}</pre>
      <div v-else-if="kind === 'docx'" class="docx-wrap">
        <div v-if="renderingDocx" class="preview-state" role="status">正在渲染 Word 文档…</div>
        <div v-if="docxError" class="preview-state">{{ docxError }}</div>
        <div ref="docxEl" class="docx-body" />
      </div>
    </div>
  </AppDialog>
</template>

<style scoped>
.preview-state {
  padding: 48px 0;
  color: var(--cd-color-ink-muted);
  text-align: center;
}

.preview-root {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.preview-toolbar {
  position: sticky;
  top: 0;
  z-index: 2;
  display: flex;
  justify-content: flex-end;
}

/* 全屏时让预览内容占满可视高度 */
.preview-root.is-fullscreen .preview-image,
.preview-root.is-fullscreen .preview-video,
.preview-root.is-fullscreen .preview-frame,
.preview-root.is-fullscreen .markdown-body,
.preview-root.is-fullscreen .preview-text,
.preview-root.is-fullscreen .csv-wrap,
.preview-root.is-fullscreen .docx-wrap {
  max-height: calc(100vh - 180px);
  min-height: calc(100vh - 180px);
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

.preview-text {
  max-height: 70vh;
  margin: 0;
  padding: 12px 16px;
  overflow: auto;
  font-family: var(--cd-font-mono);
  font-size: 13px;
  line-height: 1.6;
  color: var(--cd-color-ink);
  white-space: pre-wrap;
  word-break: break-word;
  background: var(--cd-color-surface-muted);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
}

/* CSV 表格预览：表头吸顶、横向滚动、大文件截断提示 */
.csv-wrap {
  display: flex;
  flex-direction: column;
  max-height: 70vh;
  overflow: hidden;
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
}

.csv-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.csv-table {
  width: max-content;
  min-width: 100%;
  border-collapse: collapse;
  font-size: 13px;
  line-height: 1.6;
  color: var(--cd-color-ink);
}

.csv-table th,
.csv-table td {
  padding: 6px 12px;
  border: 1px solid var(--cd-color-border);
  text-align: left;
  white-space: nowrap;
}

.csv-table th {
  position: sticky;
  top: 0;
  z-index: 1;
  font-weight: 600;
  background: var(--cd-color-surface-muted);
}

.csv-truncated {
  padding: 8px 12px;
  font-size: 12px;
  color: var(--cd-color-ink-muted);
  background: var(--cd-color-surface-muted);
  border-top: 1px solid var(--cd-color-border);
}

/* Markdown 渲染排版 */
.markdown-body {
  max-height: 70vh;
  padding: 4px 8px;
  overflow: auto;
  line-height: 1.75;
  color: var(--cd-color-ink);
  word-break: break-word;
}

.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  margin: 1.1em 0 0.5em;
  font-weight: 600;
  line-height: 1.3;
  color: var(--cd-color-ink);
}

.markdown-body :deep(h1) {
  font-size: 1.6em;
  border-bottom: 1px solid var(--cd-color-border);
  padding-bottom: 0.3em;
}

.markdown-body :deep(h2) {
  font-size: 1.35em;
  border-bottom: 1px solid var(--cd-color-border);
  padding-bottom: 0.25em;
}

.markdown-body :deep(h3) {
  font-size: 1.15em;
}

.markdown-body :deep(p) {
  margin: 0.6em 0;
}

.markdown-body :deep(a) {
  color: var(--cd-color-primary);
  text-decoration: underline;
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  padding-left: 1.6em;
  margin: 0.5em 0;
}

.markdown-body :deep(li) {
  margin: 0.25em 0;
}

.markdown-body :deep(blockquote) {
  margin: 0.8em 0;
  padding: 0.2em 1em;
  color: var(--cd-color-ink-soft);
  border-left: 4px solid var(--cd-color-border-strong);
  background: var(--cd-color-surface-muted);
}

.markdown-body :deep(code) {
  padding: 0.15em 0.4em;
  font-family: var(--cd-font-mono);
  font-size: 0.9em;
  background: var(--cd-color-surface-muted);
  border-radius: var(--cd-radius-sm);
}

.markdown-body :deep(pre) {
  padding: 12px 14px;
  overflow: auto;
  background: var(--cd-color-surface-muted);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
}

.markdown-body :deep(pre code) {
  padding: 0;
  background: transparent;
}

.markdown-body :deep(table) {
  width: 100%;
  margin: 0.8em 0;
  border-collapse: collapse;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  padding: 6px 10px;
  border: 1px solid var(--cd-color-border);
  text-align: left;
}

.markdown-body :deep(th) {
  background: var(--cd-color-surface-muted);
}

.markdown-body :deep(img) {
  max-width: 100%;
  height: auto;
  border-radius: var(--cd-radius-sm);
}

.markdown-body :deep(hr) {
  margin: 1.2em 0;
  border: 0;
  border-top: 1px solid var(--cd-color-border);
}

/* Word(docx) 渲染容器 */
.docx-wrap {
  max-height: 70vh;
  overflow: auto;
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
  background: var(--cd-color-surface-muted);
}

.docx-body :deep(.docx-wrapper) {
  padding: 16px;
  background: var(--cd-color-surface-muted);
}

.docx-body :deep(.docx-wrapper > section.docx) {
  margin: 0 auto 16px;
  box-shadow: var(--cd-shadow-2);
}
</style>
