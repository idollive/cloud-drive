<template>
  <div class="edit-page">
    <header class="edit-header">
      <div class="left">
        <el-button text :icon="ArrowLeft" @click="goBack">返回</el-button>
        <span class="file-name">{{ file.name || (isMd ? 'Markdown 编辑' : '文本编辑') }}</span>
        <el-tag size="small" type="info" effect="plain">v{{ currentVersion }}</el-tag>
        <el-tag v-if="readOnly" size="small" type="warning" effect="plain">只读</el-tag>
      </div>
      <div class="right">
        <span class="save-status" :class="statusClass">{{ statusText }}</span>
        <el-switch
          v-model="autosaveEnabled"
          size="small"
          inline-prompt
          active-text="自动保存"
          inactive-text="手动"
          @change="onAutosaveToggle"
        />
        <el-button :icon="Clock" @click="versionsVisible = true">版本</el-button>
        <el-button type="primary" :icon="Check" :loading="saving" :disabled="readOnly || lockLost" @click="save()">
          保存
        </el-button>
      </div>
    </header>

    <div v-if="loadError" class="edit-error">
      <AppErrorState :message="loadError" @retry="load" />
    </div>
    <div v-else class="edit-body" :class="{ 'is-split': isCsv }" v-loading="loading">
      <MdEditor
        v-if="!loading"
        v-model="text"
        :theme="editorTheme"
        :preview-theme="'github'"
        :read-only="readOnly"
        :code-theme="codeTheme"
        :preview="isMd"
        :toolbars-exclude="excludedToolbars"
        :sanitize="formatHtmlSource"
        style="height: 100%"
        @onSave="save"
      />
      <div v-if="!loading && isCsv" class="csv-preview">
        <div v-if="csvRows.length" class="csv-table-wrap">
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
        <div v-else class="csv-empty">暂无内容，输入 CSV 后此处实时预览表格</div>
      </div>
    </div>

    <VersionDialog v-model="versionsVisible" :file="file" @success="onVersionChanged" />
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Check, Clock } from '@element-plus/icons-vue'
import { MdEditor } from 'md-editor-v3'
import 'md-editor-v3/lib/style.css'
import {
  closeEditSession,
  deleteEditDraft,
  getFile,
  getPreviewContent,
  openEditSession,
  renewEditLock,
  saveEditDraft,
  saveFileContent
} from '../api/file'
import { currentTheme } from '../utils/theme'
import { formatHtmlSource } from '../utils/format'
import { parseCsv } from '../utils/csv'
import { AppErrorState } from '../components/ui'
import VersionDialog from '../components/VersionDialog.vue'

const route = useRoute()
const router = useRouter()
const fileId = route.params.id
const localKey = `md_local_draft_${fileId}`

const file = ref({ id: Number(fileId), name: '' })
const text = ref('')
const savedText = ref('')
const persistedText = ref('')
const currentVersion = ref(1)
const lockToken = ref('')
const loading = ref(false)
const saving = ref(false)
const saveError = ref(false)
const loadError = ref('')
const readOnly = ref(false)
const lockLost = ref(false)
const offline = ref(!navigator.onLine)
const versionsVisible = ref(false)
const editorTheme = ref(currentTheme() === 'dark' ? 'dark' : 'light')
const autosaveEnabled = ref(localStorage.getItem('md_autosave') !== '0')
const draftState = ref('') // '' | 'dirty' | 'draft-saved' | 'offline'
const draftSavedAt = ref('')

let autosaveTimer = null
let renewTimer = null
let themeObserver = null

const dirty = computed(() => text.value !== savedText.value)
const unsaved = computed(() => text.value !== persistedText.value)
const codeTheme = computed(() => (editorTheme.value === 'dark' ? 'atom' : 'github'))

// ---------- 文件类型：md 双栏预览 / txt 纯编辑 / csv 表格预览 ----------
const fileExt = computed(() => {
  const name = file.value?.name || ''
  const dot = name.lastIndexOf('.')
  return dot > 0 ? name.slice(dot + 1).toLowerCase() : ''
})
const isMd = computed(() => fileExt.value === 'md')
const isCsv = computed(() => fileExt.value === 'csv')
const excludedToolbars = computed(() =>
  isMd.value ? ['github'] : ['github', 'preview', 'htmlPreview', 'catalog']
)
const csvRows = computed(() => (isCsv.value ? parseCsv(text.value) : []))
const statusText = computed(() => {
  if (saving.value) return '保存中…'
  if (saveError.value) return '保存失败'
  if (readOnly.value) return '只读（他人编辑中）'
  if (lockLost.value) return '编辑锁失效'
  if (offline.value || draftState.value === 'offline') return '离线（本地草稿）'
  if (draftState.value === 'draft-saved' && draftSavedAt.value) return '草稿已保存 ' + formatTime(draftSavedAt.value)
  if (dirty.value) return '未保存'
  return '已保存'
})
const statusClass = computed(() => ({
  'is-saving': saving.value,
  'is-error': saveError.value || lockLost.value,
  'is-dirty': !saving.value && !saveError.value && (dirty.value || draftState.value === 'dirty'),
  'is-offline': offline.value || draftState.value === 'offline'
}))

function formatTime(iso) {
  try {
    return new Date(iso).toLocaleTimeString('zh-CN', { hour12: false })
  } catch {
    return ''
  }
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    // 1) 打开编辑会话（加锁），拿基准版本与草稿
    let session = null
    try {
      const res = await openEditSession(fileId)
      session = res?.data || res
    } catch (e) {
      if (e?.code === 30018) {
        readOnly.value = true
        ElMessage.warning('文件正在被其他用户编辑，已以只读方式打开')
      } else {
        throw e
      }
    }
    // 2) 文件元信息
    const infoRes = await getFile(fileId)
    const info = infoRes?.data || infoRes
    if (!info || !/\.(md|txt|csv)$/i.test(info.name || '')) {
      loadError.value = '仅支持在线编辑 md、txt、csv 文件'
      return
    }
    file.value = { id: info.id, name: info.name }
    currentVersion.value = session?.baseVersion || info.currentVersion || 1
    if (session?.lockToken) lockToken.value = session.lockToken
    // 3) 读取服务端内容
    const buffer = await getPreviewContent(fileId, { params: { v: currentVersion.value, t: Date.now() } })
    const serverText = new TextDecoder('utf-8').decode(buffer)
    text.value = serverText
    savedText.value = serverText
    persistedText.value = serverText
    // 4) 草稿恢复（服务端草稿 + 本地草稿，取最新且与当前内容不同者）
    await maybeRestoreDraft(serverText, session?.draft)
  } catch (e) {
    loadError.value = e?.message || '文件加载失败'
  } finally {
    loading.value = false
  }
}

async function maybeRestoreDraft(serverText, serverDraft) {
  const candidates = []
  if (serverDraft && typeof serverDraft.content === 'string' && serverDraft.content !== serverText) {
    candidates.push({ content: serverDraft.content, at: serverDraft.savedAt, source: '服务端草稿' })
  }
  const localRaw = localStorage.getItem(localKey)
  if (localRaw) {
    try {
      const local = JSON.parse(localRaw)
      if (local && local.baseVersion === currentVersion.value && local.content !== serverText) {
        candidates.push({ content: local.content, at: local.at, source: '本地草稿' })
      }
    } catch {
      /* ignore */
    }
  }
  if (!candidates.length) return
  candidates.sort((a, b) => String(b.at || '').localeCompare(String(a.at || '')))
  const chosen = candidates[0]
  try {
    await ElMessageBox.confirm(
      `检测到${chosen.source}${chosen.at ? '（' + formatTime(chosen.at) + '）' : ''}，是否恢复未保存的内容？`,
      '恢复未保存内容',
      { confirmButtonText: '恢复', cancelButtonText: '忽略', type: 'info' }
    )
    text.value = chosen.content
    draftState.value = 'dirty'
  } catch {
    // 忽略草稿：删除服务端与本地草稿，避免下次进入再次提示
    deleteEditDraft(fileId).catch(() => {})
    clearLocalDraft()
  }
}

function scheduleAutosave() {
  if (!autosaveEnabled.value || readOnly.value || lockLost.value) return
  clearTimeout(autosaveTimer)
  autosaveTimer = setTimeout(() => doAutosave(0), 3000)
}

watch(text, () => {
  if (text.value !== savedText.value) {
    draftState.value = 'dirty'
    scheduleAutosave()
  }
})

async function doAutosave(attempt) {
  if (!dirty.value || readOnly.value || lockLost.value) return
  if (!navigator.onLine) {
    offline.value = true
    persistLocalDraft()
    draftState.value = 'offline'
    return
  }
  try {
    const res = await saveEditDraft(fileId, {
      lockToken: lockToken.value,
      baseVersion: currentVersion.value,
      content: text.value
    })
    offline.value = false
    draftSavedAt.value = res?.data?.savedAt || new Date().toISOString()
    draftState.value = 'draft-saved'
    persistedText.value = text.value
    clearLocalDraft()
  } catch (e) {
    if (e?.code === 30019) {
      lockLost.value = true
      return
    }
    if (attempt < 5) {
      const delay = Math.min(1000 * Math.pow(2, attempt), 8000)
      setTimeout(() => doAutosave(attempt + 1), delay)
    } else {
      persistLocalDraft()
      draftState.value = 'offline'
    }
  }
}

function persistLocalDraft() {
  try {
    localStorage.setItem(localKey, JSON.stringify({
      content: text.value,
      baseVersion: currentVersion.value,
      at: new Date().toISOString()
    }))
    persistedText.value = text.value
  } catch {
    /* ignore */
  }
}

function clearLocalDraft() {
  try {
    localStorage.removeItem(localKey)
  } catch {
    /* ignore */
  }
}

function onAutosaveToggle(value) {
  localStorage.setItem('md_autosave', value ? '1' : '0')
  if (value) {
    scheduleAutosave()
  } else {
    clearTimeout(autosaveTimer)
  }
}

async function save() {
  if (saving.value || readOnly.value) return
  if (lockLost.value) {
    ElMessage.error('编辑锁已失效，请重新打开编辑器')
    return
  }
  if (!dirty.value) {
    ElMessage.info('内容未变化，无需保存')
    return
  }
  saving.value = true
  saveError.value = false
  try {
    const res = await saveFileContent(fileId, {
      content: text.value,
      baseVersion: currentVersion.value,
      remark: '在线编辑保存'
    })
    const updated = res?.data || res
    currentVersion.value = updated?.currentVersion || currentVersion.value + 1
    savedText.value = text.value
    persistedText.value = text.value
    draftState.value = ''
    clearLocalDraft()
    ElMessage.success('已保存，生成 v' + currentVersion.value)
  } catch (e) {
    saveError.value = true
    if (e?.code === 30017) {
      ElMessage.error('文件已被其他会话更新，请刷新后重试')
    } else if (e?.code === 30019) {
      lockLost.value = true
      ElMessage.error('编辑锁已失效，请重新打开编辑器')
    } else {
      ElMessage.error(e?.message || '保存失败')
    }
  } finally {
    saving.value = false
  }
}

async function renewLock() {
  if (!lockToken.value || readOnly.value) return
  try {
    await renewEditLock(fileId, lockToken.value)
  } catch (e) {
    if (e?.code === 30019) lockLost.value = true
  }
}

async function onVersionChanged() {
  ElMessage.info('版本已变更，正在重新加载')
  await load()
}

function goBack() {
  // 离开确认统一由路由守卫处理，避免重复弹窗
  router.push('/')
}

onBeforeRouteLeave(async () => {
  if (!unsaved.value) return true
  try {
    await ElMessageBox.confirm('有未保存的修改，确认离开？', '提示', { type: 'warning' })
    persistLocalDraft()
    return true
  } catch {
    return false
  }
})

function onKeydown(e) {
  if ((e.ctrlKey || e.metaKey) && (e.key === 's' || e.key === 'S')) {
    e.preventDefault()
    save()
  }
}
function onBeforeUnload(e) {
  if (unsaved.value) {
    persistLocalDraft()
    e.preventDefault()
    e.returnValue = ''
  }
}
function handleOnline() {
  offline.value = false
  if (dirty.value) doAutosave(0)
}
function handleOffline() {
  offline.value = true
  persistLocalDraft()
  draftState.value = 'offline'
}

onMounted(() => {
  load()
  editorTheme.value = currentTheme() === 'dark' ? 'dark' : 'light'
  themeObserver = new MutationObserver(() => {
    editorTheme.value = currentTheme() === 'dark' ? 'dark' : 'light'
  })
  themeObserver.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] })
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('beforeunload', onBeforeUnload)
  window.addEventListener('online', handleOnline)
  window.addEventListener('offline', handleOffline)
  renewTimer = setInterval(renewLock, 3 * 60 * 1000)
})
onBeforeUnmount(() => {
  clearTimeout(autosaveTimer)
  clearInterval(renewTimer)
  if (themeObserver) themeObserver.disconnect()
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('beforeunload', onBeforeUnload)
  window.removeEventListener('online', handleOnline)
  window.removeEventListener('offline', handleOffline)
  if (lockToken.value && navigator.onLine) {
    closeEditSession(fileId, lockToken.value).catch(() => {})
  }
})
</script>

<style scoped>
.edit-page {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: var(--cd-color-bg);
}

.edit-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 56px;
  padding: 0 16px;
  background: var(--cd-color-surface);
  border-bottom: 1px solid var(--cd-color-border);
}

.edit-header .left,
.edit-header .right {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.file-name {
  overflow: hidden;
  font-weight: 600;
  color: var(--cd-color-ink);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.save-status {
  font-size: 13px;
  color: var(--cd-color-ink-muted);
  white-space: nowrap;
}

.save-status.is-dirty {
  color: var(--cd-color-warning);
}

.save-status.is-saving {
  color: var(--cd-color-primary);
}

.save-status.is-error {
  color: var(--cd-color-danger);
}

.save-status.is-offline {
  color: var(--cd-color-warning);
}

.edit-body {
  flex: 1;
  min-height: 0;
  padding: 0;
}

/* csv 双栏：左编辑右表格预览 */
.edit-body.is-split {
  display: flex;
}

.edit-body.is-split > :deep(.md-editor) {
  flex: 1;
  min-width: 0;
}

.csv-preview {
  flex: 1;
  min-width: 0;
  overflow: auto;
  padding: 16px;
  background: var(--cd-color-surface);
  border-inline-start: 1px solid var(--cd-color-border);
}

.csv-table-wrap {
  min-width: 100%;
  width: max-content;
}

.csv-table {
  border-collapse: collapse;
  font-size: 13px;
  line-height: 1.6;
  color: var(--cd-color-ink);
}

.csv-table th,
.csv-table td {
  border: 1px solid var(--cd-color-border);
  padding: 6px 12px;
  text-align: start;
  white-space: nowrap;
}

.csv-table th {
  position: sticky;
  top: 0;
  z-index: 1;
  background: var(--cd-color-surface-muted);
  font-weight: 600;
}

.csv-empty {
  padding: 48px 16px;
  text-align: center;
  color: var(--cd-color-ink-muted);
  font-size: 13px;
}

/* 代码头部保持吸顶，但仅在预览内容内参与层叠，避免遮挡版本弹层等浮层。 */
.edit-body :deep(.md-editor-preview .md-editor-code .md-editor-code-head) {
  z-index: 1;
}

/* HTML 源码预览保留换行与缩进，长行仅在必要时折行。 */
.edit-body :deep(.md-editor-preview-wrapper .md-editor-html) {
  box-sizing: border-box;
  min-height: 100%;
  margin: 0;
  padding: 16px 20px;
  color: var(--cd-color-ink-soft);
  font-family: var(--cd-font-mono);
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: normal;
  overflow-wrap: break-word;
  tab-size: 2;
  background: var(--cd-color-surface-muted);
}

.edit-error {
  padding: 48px 16px;
}
</style>
