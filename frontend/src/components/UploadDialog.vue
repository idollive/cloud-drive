<template>
  <AppDialog
    :model-value="modelValue"
    :title="dialogTitle"
    :close-on-click-modal="false"
    @update:model-value="handleVisible"
    @closed="handleClosed"
  >
    <div v-if="!overwriteId && pendingTasks.length && !file" class="pending">
      <div class="pending-title">未完成的上传（重新选择同一文件即可续传）</div>
      <div v-for="item in pendingTasks" :key="item.uploadId" class="pending-item">
        <div class="pending-info">
          <div class="name">{{ item.fileName }}</div>
          <div class="meta">
            {{ formatSize(item.fileSize) }} · 已上传 {{ item.uploadedChunks.length }}/{{ item.totalChunks }} 片
          </div>
        </div>
        <div class="pending-actions">
          <el-button size="small" @click="pickResume(item)">继续</el-button>
          <el-button size="small" text type="danger" @click="dropTask(item)">移除</el-button>
        </div>
      </div>
    </div>

    <div v-if="!file" class="picker">
      <el-button type="primary" plain @click="choose">选择文件</el-button>
      <span class="hint">支持断点续传，单文件最大 2GB</span>
      <input ref="inputRef" type="file" class="hidden-input" @change="onFileChange" />
    </div>

    <div v-if="file" class="detail">
      <div class="file-name">{{ file.name }}</div>
      <div class="meta">{{ formatSize(file.size) }}</div>
      <div v-if="overwriteId" class="overwrite-tip">
        覆盖上传将生成新版本，原内容可在「版本」中查看
      </div>
      <el-progress :percentage="percent" :status="progressStatus" aria-label="上传进度" />
      <div class="phase">{{ phaseText }}</div>
      <div v-if="uploadError" class="upload-error" role="alert" aria-live="polite">
        <span>{{ uploadError }}</span>
        <el-button link type="primary" @click="start">重试</el-button>
      </div>
      <div class="actions">
        <el-button v-if="status === 'uploading'" @click="togglePause">
          {{ paused ? '继续上传' : '暂停' }}
        </el-button>
        <el-button v-if="status === 'idle'" type="primary" @click="start">开始上传</el-button>
        <el-button v-if="status === 'done'" type="primary" @click="reset">继续上传其他文件</el-button>
      </div>
    </div>
  </AppDialog>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { formatSize } from '../utils/format'
import { sha256Blob, sha256File } from '../utils/sha256'
import { mergeUpload, uploadCheck, uploadChunk, uploadInit, uploadStatus } from '../api/file'
import { isRequestCancelled } from '../api/request'
import { AppDialog } from './ui'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  folderId: { type: Number, default: 0 },
  /** 覆盖上传目标文件 { id, name, size, folderId? }；设置后跳过秒传并生成新版本 */
  overwriteFile: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'success'])

const STORAGE_KEY = 'cloud_drive_upload_tasks'
const inputRef = ref(null)
const file = ref(null)
const sha = ref('')
const task = ref(null)
const pendingTasks = ref([])
const resuming = ref(null)
const status = ref('idle')
const paused = ref(false)
const percent = ref(0)
const phaseText = ref('')
const uploadError = ref('')
const uploadedBytes = ref(0)
let cancelled = false
// TD5：每次上传任务一个 AbortController；关闭/卸载时 abort 在途分片
let abortController = null
let runId = 0

/** 开启新一次上传：先终止上一次在途请求，再创建新的取消控制器 */
function startRun() {
  if (abortController) {
    abortController.abort()
  }
  abortController = new AbortController()
  runId += 1
  return { id: runId, signal: abortController.signal }
}

/** 终止在途上传请求，并使旧异步流程的回调失效 */
function abortActiveUpload() {
  runId += 1
  if (abortController) {
    abortController.abort()
    abortController = null
  }
}

const progressStatus = computed(() => (status.value === 'done' ? 'success' : undefined))
const overwriteId = computed(() => {
  const id = props.overwriteFile?.id
  return id === undefined || id === null || id === '' ? null : id
})
const dialogTitle = computed(() =>
  overwriteId.value
    ? '上传新版本 · ' + (props.overwriteFile?.name || '原文件')
    : '上传文件'
)

function loadTasks() {
  try {
    const list = JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]')
    pendingTasks.value = Array.isArray(list) ? list : []
  } catch {
    pendingTasks.value = []
  }
}

function saveTask() {
  if (!task.value) return
  const list = pendingTasks.value.filter((item) => item.uploadId !== task.value.uploadId)
  list.unshift(task.value)
  pendingTasks.value = list
  localStorage.setItem(STORAGE_KEY, JSON.stringify(list))
}

function removeTask(uploadId) {
  pendingTasks.value = pendingTasks.value.filter((item) => item.uploadId !== uploadId)
  localStorage.setItem(STORAGE_KEY, JSON.stringify(pendingTasks.value))
}

function dropTask(item) {
  removeTask(item.uploadId)
  if (task.value && task.value.uploadId === item.uploadId) {
    task.value = null
  }
}

function handleVisible(value) {
  emit('update:modelValue', value)
  if (value) {
    loadTasks()
  }
}

function handleClosed() {
  cancelled = true
  paused.value = true
  // TD5：关闭对话框即取消在途分片请求，已上传分片保留在 task 中可续传
  abortActiveUpload()
  file.value = null
  task.value = null
  resuming.value = null
  status.value = 'idle'
  paused.value = false
  percent.value = 0
  phaseText.value = ''
  uploadedBytes.value = 0
}

function choose() {
  inputRef.value.value = ''
  inputRef.value.click()
}

function pickResume(item) {
  resuming.value = item
  choose()
}

function onFileChange(event) {
  const selected = event.target.files?.[0]
  if (!selected) return
  if (resuming.value) {
    if (selected.size !== resuming.value.fileSize) {
      ElMessage.warning('请选择与上次大小一致的文件')
      return
    }
  }
  file.value = selected
  status.value = 'idle'
  percent.value = 0
  phaseText.value = '准备就绪'
  uploadError.value = ''
  cancelled = false
}

function reset() {
  file.value = null
  task.value = null
  resuming.value = null
  status.value = 'idle'
  paused.value = false
  percent.value = 0
  phaseText.value = ''
  loadTasks()
}

function chunkSizeOf(taskItem, index) {
  const start = index * taskItem.chunkSize
  return Math.min(taskItem.chunkSize, taskItem.fileSize - start)
}

function recalcUploaded() {
  if (!task.value) return
  uploadedBytes.value = task.value.uploadedChunks.reduce(
    (sum, index) => sum + chunkSizeOf(task.value, index),
    0
  )
  percent.value = Math.min(90, Math.round((uploadedBytes.value / task.value.fileSize) * 90))
}

async function start() {
  if (!file.value || !file.value.size) {
    ElMessage.warning('请选择文件')
    return
  }
  cancelled = false
  const run = startRun()
  status.value = 'hashing'
  percent.value = 0
  uploadError.value = ''
  phaseText.value = '正在计算 SHA-256…'
  try {
    const digest = await sha256File(file.value, (value) => {
      percent.value = Math.round(value * 0.1)
    })
    sha.value = digest
    // 覆盖上传必须落到指定文件，不能命中秒传，直接初始化上传会话
    if (!overwriteId.value) {
      phaseText.value = '正在校验是否可秒传…'
      percent.value = 12
      const check = await uploadCheck(
        {
          name: file.value.name,
          size: file.value.size,
          sha256: digest,
          folderId: props.folderId || 0
        },
        { signal: run.signal }
      )
      if (check.data?.hit) {
        percent.value = 100
        status.value = 'done'
        phaseText.value = '命中已有文件，秒传完成'
        ElMessage.success('秒传成功')
        emit('success')
        return
      }
    }

    let uploadTask = null
    if (!overwriteId.value && resuming.value && resuming.value.sha256 === digest) {
      uploadTask = { ...resuming.value }
    }
    if (uploadTask) {
      // 续传始终是新建文件上传，避免旧任务遗留的 fileId 触发意外覆盖
      uploadTask.fileId = null
      const rest = await uploadStatus(uploadTask.uploadId, { signal: run.signal })
      uploadTask.chunkSize = rest.data.chunkSize
      uploadTask.totalChunks = rest.data.totalChunks
      uploadTask.uploadedChunks = rest.data.uploadedChunks || []
      phaseText.value = '正在续传…'
    } else {
      const initPayload = {
        fileName: file.value.name,
        fileSize: file.value.size,
        sha256: digest,
        folderId: props.folderId || 0
      }
      if (overwriteId.value) {
        // 与 merge 传同一个 fileId，后端据此覆盖目标文件并生成新版本
        initPayload.fileId = overwriteId.value
      }
      const init = await uploadInit(initPayload, { signal: run.signal })
      uploadTask = {
        uploadId: init.data.uploadId,
        fileName: file.value.name,
        fileSize: file.value.size,
        sha256: digest,
        chunkSize: init.data.chunkSize,
        totalChunks: init.data.totalChunks,
        folderId: props.folderId || 0,
        fileId: overwriteId.value,
        uploadedChunks: init.data.uploadedChunks || []
      }
    }
    task.value = uploadTask
    resuming.value = null
    saveTask()
    recalcUploaded()
    await uploadMissing(run)
  } catch (error) {
    // 取消（关闭对话框/卸载）属于正常控制流：不提示、不改状态
    if (isRequestCancelled(error) || run.id !== runId || cancelled) {
      return
    }
    status.value = 'idle'
    uploadError.value = error?.message ? '上传失败：' + error.message : '上传失败，请重试'
    phaseText.value = uploadError.value
  }
}

async function uploadMissing(run) {
  if (!run) {
    run = startRun()
  }
  const current = task.value
  if (!current) return
  status.value = 'uploading'
  paused.value = false
  phaseText.value = '正在上传分片…'
  recalcUploaded()
  const uploaded = new Set(current.uploadedChunks)
  const missing = []
  for (let index = 0; index < current.totalChunks; index += 1) {
    if (!uploaded.has(index)) {
      missing.push(index)
    }
  }
  const cursor = { value: 0 }
  const worker = async () => {
    while (!paused.value && !run.signal.aborted && run.id === runId && cursor.value < missing.length) {
      const index = missing[cursor.value]
      cursor.value += 1
      await uploadOne(index, run)
    }
  }
  const workers = []
  for (let i = 0; i < Math.min(3, missing.length); i += 1) {
    workers.push(worker())
  }
  try {
    await Promise.all(workers)
  } catch (error) {
    if (isRequestCancelled(error) || run.id !== runId || cancelled) {
      return
    }
    status.value = 'idle'
    uploadError.value = error?.message ? '上传失败：' + error.message : '上传失败，请重试'
    phaseText.value = uploadError.value
    return
  }
  if (paused.value) {
    phaseText.value = '已暂停，可关闭后重新选择同一文件续传'
    status.value = 'uploading'
    saveTask()
    return
  }
  status.value = 'merging'
  percent.value = 95
  phaseText.value = '正在合并分片…'
  try {
    await mergeUpload(current.uploadId, current.fileId ?? overwriteId.value, { signal: run.signal })
    removeTask(current.uploadId)
    task.value = null
    status.value = 'done'
    percent.value = 100
    phaseText.value = overwriteId.value ? '新版本上传完成' : '上传完成'
    ElMessage.success(overwriteId.value ? '新版本上传完成' : '上传完成')
    emit('success', { overwrite: !!overwriteId.value, fileId: overwriteId.value || undefined })
  } catch (error) {
    if (isRequestCancelled(error) || run.id !== runId || cancelled) {
      return
    }
    status.value = 'idle'
    percent.value = 90
    phaseText.value = '合并失败：' + (error?.message || '未知错误')
  }
}

async function uploadOne(index, run) {
  const current = task.value
  if (cancelled || !current || run.signal.aborted || run.id !== runId) return
  const start = index * current.chunkSize
  const end = Math.min(start + current.chunkSize, current.fileSize)
  const blob = file.value.slice(start, end)
  const digest = await sha256Blob(blob)
  if (run.signal.aborted) return
  const form = new FormData()
  form.append('uploadId', current.uploadId)
  form.append('chunkIndex', String(index))
  form.append('chunk', blob, 'chunk-' + index)
  form.append('chunkSha256', digest)
  await uploadChunk(form, undefined, { signal: run.signal })
  if (!current.uploadedChunks.includes(index)) {
    current.uploadedChunks.push(index)
    current.uploadedChunks.sort((a, b) => a - b)
  }
  recalcUploaded()
  saveTask()
}

function togglePause() {
  if (status.value !== 'uploading') return
  paused.value = !paused.value
  if (paused.value) {
    phaseText.value = '正在暂停…'
  } else {
    uploadMissing()
  }
}

onBeforeUnmount(() => {
  // TD5：组件卸载时取消在途分片请求
  cancelled = true
  paused.value = true
  abortActiveUpload()
})

watch(
  () => props.modelValue,
  (value) => {
    if (value) {
      loadTasks()
    }
  }
)
</script>

<style scoped>
.pending {
  margin-bottom: 16px;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
}

.pending-title {
  margin-bottom: 8px;
  font-size: 13px;
  color: #606266;
}

.pending-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 0;
  gap: 12px;
}

.pending-info .name {
  font-size: 14px;
  color: #303133;
}

.meta {
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
}

.picker {
  display: flex;
  align-items: center;
  gap: 12px;
}

.hint {
  font-size: 12px;
  color: #909399;
}

.hidden-input {
  display: none;
}

.detail .file-name {
  font-size: 15px;
  font-weight: 500;
  margin-bottom: 4px;
}

.detail .meta {
  margin-bottom: 12px;
}

.overwrite-tip {
  margin-bottom: 12px;
  padding: 8px 12px;
  font-size: 12px;
  color: #b88230;
  background: #fdf6ec;
  border-radius: 4px;
}

.phase {
  margin: 10px 0 16px;
  font-size: 13px;
  color: #606266;
}

.actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.upload-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--cd-space-2);
  margin: 4px 0 14px;
  padding: var(--cd-space-2) var(--cd-space-3);
  color: var(--cd-color-danger);
  font-size: 12px;
  background: var(--cd-color-danger-soft);
  border: 1px solid #f3c7c2;
  border-radius: var(--cd-radius-sm);
}

.phase {
  color: var(--cd-color-ink-soft);
}

.overwrite-tip {
  color: var(--cd-color-warning);
  background: var(--cd-color-warning-soft);
}
</style>