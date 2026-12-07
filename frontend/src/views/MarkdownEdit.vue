<template>
  <div class="edit-page">
    <header class="edit-header">
      <div class="left">
        <el-button text :icon="ArrowLeft" @click="goBack">返回</el-button>
        <span class="file-name">{{ file.name || 'Markdown 编辑' }}</span>
        <el-tag size="small" type="info" effect="plain">v{{ currentVersion }}</el-tag>
      </div>
      <div class="right">
        <span class="save-status" :class="statusClass">{{ statusText }}</span>
        <el-button :icon="Clock" @click="versionsVisible = true">版本</el-button>
        <el-button type="primary" :icon="Check" :loading="saving" @click="save()">保存</el-button>
      </div>
    </header>

    <div v-if="loadError" class="edit-error">
      <AppErrorState :message="loadError" @retry="load" />
    </div>
    <div v-else class="edit-body" v-loading="loading">
      <MdEditor
        v-if="!loading"
        v-model="text"
        :theme="editorTheme"
        :preview-theme="editorTheme === 'dark' ? 'github' : 'github'"
        style="height: 100%"
      />
    </div>

    <VersionDialog v-model="versionsVisible" :file="file" @success="onVersionChanged" />
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Check, Clock } from '@element-plus/icons-vue'
import { MdEditor } from 'md-editor-v3'
import 'md-editor-v3/lib/style.css'
import { getFile, getPreviewContent, saveFileContent } from '../api/file'
import { currentTheme } from '../utils/theme'
import { AppErrorState } from '../components/ui'
import VersionDialog from '../components/VersionDialog.vue'

const route = useRoute()
const router = useRouter()

const file = ref({ id: Number(route.params.id), name: '' })
const text = ref('')
const savedText = ref('')
const currentVersion = ref(1)
const loading = ref(false)
const saving = ref(false)
const saveError = ref(false)
const loadError = ref('')
const versionsVisible = ref(false)
const editorTheme = ref(currentTheme() === 'dark' ? 'dark' : 'light')

const dirty = computed(() => text.value !== savedText.value)
const statusText = computed(() => {
  if (saving.value) return '保存中…'
  if (saveError.value) return '保存失败'
  if (dirty.value) return '未保存'
  return '已保存'
})
const statusClass = computed(() => ({
  'is-saving': saving.value,
  'is-error': saveError.value,
  'is-dirty': !saving.value && !saveError.value && dirty.value
}))

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await getFile(route.params.id)
    const info = res?.data || res
    if (!info || !/\.md$/i.test(info.name || '')) {
      loadError.value = '仅支持在线编辑 Markdown（.md）文件'
      return
    }
    file.value = { id: info.id, name: info.name }
    currentVersion.value = info.currentVersion || 1
    const buffer = await getPreviewContent(info.id)
    const content = new TextDecoder('utf-8').decode(buffer)
    text.value = content
    savedText.value = content
  } catch (e) {
    loadError.value = e?.message || '文件加载失败'
  } finally {
    loading.value = false
  }
}

async function save() {
  if (saving.value) return
  if (!dirty.value) {
    ElMessage.info('内容未变化，无需保存')
    return
  }
  saving.value = true
  saveError.value = false
  try {
    const res = await saveFileContent(file.value.id, {
      content: text.value,
      baseVersion: currentVersion.value,
      remark: '在线编辑保存'
    })
    const updated = res?.data || res
    currentVersion.value = updated?.currentVersion || currentVersion.value + 1
    savedText.value = text.value
    ElMessage.success('已保存，生成 v' + currentVersion.value)
  } catch (e) {
    saveError.value = true
    if (e?.code === 30017) {
      ElMessage.error('文件已被其他会话更新，请刷新后重试')
    } else {
      ElMessage.error(e?.message || '保存失败')
    }
  } finally {
    saving.value = false
  }
}

async function onVersionChanged() {
  ElMessage.info('版本已变更，正在重新加载')
  await load()
}

async function goBack() {
  if (dirty.value) {
    try {
      await ElMessageBox.confirm('有未保存的修改，确认离开？', '提示', { type: 'warning' })
    } catch {
      return
    }
  }
  router.push('/')
}

onBeforeRouteLeave(async () => {
  if (!dirty.value) return true
  try {
    await ElMessageBox.confirm('有未保存的修改，确认离开？', '提示', { type: 'warning' })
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
  if (dirty.value) {
    e.preventDefault()
    e.returnValue = ''
  }
}

onMounted(() => {
  load()
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('beforeunload', onBeforeUnload)
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('beforeunload', onBeforeUnload)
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

.edit-body {
  flex: 1;
  min-height: 0;
  padding: 0;
}

.edit-error {
  padding: 48px 16px;
}
</style>
