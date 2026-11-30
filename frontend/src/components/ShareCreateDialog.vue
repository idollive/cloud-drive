<template>
  <AppDialog
    :model-value="modelValue"
    title="创建分享"
    width="min(580px, calc(100vw - 32px))"
    :close-on-click-modal="false"
    @update:model-value="emit('update:modelValue', $event)"
    @closed="reset"
  >
    <div v-if="created" class="created">
      <el-result icon="success" title="分享创建成功">
        <template #sub-title>
          <div class="share-link">{{ createdLink }}</div>
        </template>
        <template #extra>
          <el-button type="primary" @click="copyLink">复制链接</el-button>
          <el-button @click="openLink">打开分享页</el-button>
        </template>
      </el-result>
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="分享码">{{ created.shareCode }}</el-descriptions-item>
        <el-descriptions-item label="提取码">{{ created.hasExtractCode ? form.extractCode : '无' }}</el-descriptions-item>
        <el-descriptions-item label="权限">{{ permissionText(created.permission) }}</el-descriptions-item>
        <el-descriptions-item label="有效期">
          {{ created.expireTime ? formatTime(created.expireTime) : '永久有效' }}
        </el-descriptions-item>
        <el-descriptions-item label="目标" :span="2">
          {{ created.fileName || targetName }}
          <span v-if="created.fileSize !== null && created.fileSize !== undefined" class="muted">
            （{{ formatSize(created.fileSize) }}）
          </span>
        </el-descriptions-item>
      </el-descriptions>
    </div>

    <el-form v-else ref="formRef" :model="form" :rules="rules" label-width="92px">
      <el-form-item label="分享目标">
        <template v-if="preset">
          <el-tag :type="preset.targetType === 2 ? 'warning' : 'info'" effect="plain">
            {{ preset.targetType === 2 ? '文件夹' : '文件' }}
          </el-tag>
          <span class="target-name">{{ targetName }}</span>
        </template>
        <el-radio-group v-else v-model="form.targetType" @change="onTargetTypeChange">
          <el-radio-button :value="1">文件</el-radio-button>
          <el-radio-button :value="2">文件夹</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <template v-if="!preset">
        <el-form-item label="所在目录">
          <el-tree-select
            v-model="form.folderId"
            :data="folderOptions"
            node-key="id"
            :props="{ label: 'name', children: 'children' }"
            check-strictly
            default-expand-all
            :render-after-expand="false"
            style="width: 100%"
            @change="onFolderChange"
          />
        </el-form-item>
        <el-form-item v-if="form.targetType === 1" label="选择文件" prop="targetId">
          <el-select
            v-model="form.targetId"
            filterable
            placeholder="请选择要分享的文件"
            style="width: 100%"
            :loading="fileLoading"
          >
            <el-option v-for="item in fileOptions" :key="item.id" :label="item.name" :value="item.id">
              <span>{{ item.name }}</span>
              <span class="option-size">{{ formatSize(item.size) }}</span>
            </el-option>
            <template #empty>
              <div class="option-empty">当前目录暂无文件</div>
            </template>
          </el-select>
        </el-form-item>
        <el-form-item v-else label="选择文件夹" prop="targetId">
          <el-tree-select
            v-model="form.targetId"
            :data="folderTargetOptions"
            node-key="id"
            :props="{ label: 'name', children: 'children' }"
            check-strictly
            default-expand-all
            :render-after-expand="false"
            placeholder="请选择要分享的文件夹"
            style="width: 100%"
          />
        </el-form-item>
      </template>

      <el-form-item label="访问权限" prop="permission">
        <el-select v-model="form.permission" style="width: 100%">
          <el-option label="仅预览" value="PREVIEW" />
          <el-option label="可下载" value="DOWNLOAD" />
          <el-option v-if="isFolderTarget" label="可上传（访客投递）" value="UPLOAD" />
        </el-select>
      </el-form-item>

      <el-form-item label="提取码" prop="extractCode">
        <el-input
          v-model="form.extractCode"
          maxlength="4"
          inputmode="numeric"
          autocomplete="one-time-code"
          placeholder="可选，4 位数字"
          aria-label="提取码"
          style="width: 180px"
        />
        <span class="hint">留空表示无需提取码</span>
      </el-form-item>

      <el-form-item label="有效期">
        <el-select v-model="form.expireDays" style="width: 180px">
          <el-option label="永久有效" :value="0" />
          <el-option label="1 天" :value="1" />
          <el-option label="7 天" :value="7" />
          <el-option label="30 天" :value="30" />
        </el-select>
      </el-form-item>

      <el-form-item label="下载上限">
        <el-input-number v-model="form.maxDownloads" :min="0" :max="1000000" :step="1" />
        <span class="hint">0 表示不限制</span>
      </el-form-item>
    </el-form>

    <template #footer>
      <template v-if="created">
        <el-button type="primary" @click="emit('update:modelValue', false)">完成</el-button>
      </template>
      <template v-else>
        <el-button @click="emit('update:modelValue', false)">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">创建分享</el-button>
      </template>
    </template>
  </AppDialog>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getFolderTree } from '../api/folder'
import { listFiles } from '../api/file'
import { createShare } from '../api/share'
import { formatSize, formatTime } from '../utils/format'
import { AppDialog } from './ui'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  /** 从首页行操作打开时的预设目标 { targetType: 1|2, targetId, name } */
  preset: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'success'])

const formRef = ref(null)
const submitting = ref(false)
const created = ref(null)
const folderTree = ref([])
const fileOptions = ref([])
const fileLoading = ref(false)

const form = reactive({
  targetType: 1,
  targetId: null,
  folderId: 0,
  permission: 'DOWNLOAD',
  extractCode: '',
  expireDays: 7,
  maxDownloads: 0
})

const preset = computed(() => (props.preset && props.preset.targetId ? props.preset : null))
const targetName = computed(() => {
  if (preset.value) return preset.value.name || '已选目标'
  if (form.targetType === 1) {
    const hit = fileOptions.value.find((item) => item.id === form.targetId)
    return hit ? hit.name : ''
  }
  const hit = findNode(folderTree.value, form.targetId)
  return hit ? hit.name : ''
})
const isFolderTarget = computed(() =>
  preset.value ? preset.value.targetType === 2 : form.targetType === 2
)
const createdLink = computed(() => {
  if (!created.value) return ''
  return created.value.shareUrl || window.location.origin + '/s/' + created.value.shareCode
})

const folderOptions = computed(() => [{ id: 0, name: '我的文件', children: folderTree.value }])
// 分享目标为文件夹时不能选根目录「我的文件」（根不是真实 folder 实体）
const folderTargetOptions = computed(() => folderTree.value)

const rules = {
  targetId: [
    {
      validator: (rule, value, callback) => {
        if (form.targetType === 2 || preset.value) {
          callback()
          return
        }
        if (value === null || value === undefined) {
          callback(new Error('请选择要分享的文件'))
        } else {
          callback()
        }
      },
      trigger: 'change'
    }
  ],
  extractCode: [
    {
      validator: (rule, value, callback) => {
        if (!value) {
          callback()
          return
        }
        if (!/^\d{4}$/.test(value)) {
          callback(new Error('提取码需为 4 位数字'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

function findNode(nodes, id) {
  for (const node of nodes) {
    if (node.id === id) return node
    const hit = findNode(node.children || [], id)
    if (hit) return hit
  }
  return null
}

function permissionText(permission) {
  return { PREVIEW: '仅预览', DOWNLOAD: '可下载', UPLOAD: '可上传' }[permission] || permission || '-'
}

async function loadFolders() {
  try {
    const res = await getFolderTree()
    folderTree.value = res.data || []
  } catch {
    folderTree.value = []
  }
}

async function loadFiles() {
  if (form.targetType !== 1) {
    fileOptions.value = []
    return
  }
  fileLoading.value = true
  try {
    const res = await listFiles({ folderId: form.folderId, page: 1, size: 100 })
    fileOptions.value = res.data?.records || []
    if (form.targetId && !fileOptions.value.some((item) => item.id === form.targetId)) {
      if (!preset.value) form.targetId = null
    }
  } catch {
    fileOptions.value = []
  } finally {
    fileLoading.value = false
  }
}

function onFolderChange() {
  if (form.targetType === 1) {
    form.targetId = null
  }
  loadFiles()
}

function onTargetTypeChange() {
  form.targetId = null
  if (form.targetType === 2 && form.permission === 'UPLOAD') {
    form.permission = 'DOWNLOAD'
  }
  if (form.targetType === 1) loadFiles()
}

function reset() {
  created.value = null
  submitting.value = false
  form.targetType = 1
  form.targetId = null
  form.folderId = 0
  form.permission = 'DOWNLOAD'
  form.extractCode = ''
  form.expireDays = 7
  form.maxDownloads = 0
  fileOptions.value = []
  formRef.value?.clearValidate()
}

watch(
  () => props.modelValue,
  async (value) => {
    if (!value) return
    created.value = null
    if (props.preset && props.preset.targetId) {
      form.targetType = props.preset.targetType === 2 ? 2 : 1
      form.targetId = props.preset.targetId
      form.folderId = props.preset.folderId || 0
    } else {
      await loadFolders()
      await loadFiles()
    }
  }
)

async function submit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  const targetType = preset.value ? preset.value.targetType : form.targetType
  const targetId = preset.value ? preset.value.targetId : form.targetId
  if (targetType === 2 && (!targetId || targetId === 0)) {
    ElMessage.warning('请选择要分享的文件夹')
    return
  }
  submitting.value = true
  try {
    const res = await createShare({
      targetType,
      targetId,
      permission: form.permission,
      extractCode: form.extractCode || undefined,
      expireDays: form.expireDays === 0 ? null : form.expireDays,
      maxDownloads: form.maxDownloads || 0
    })
    created.value = res.data || {}
    ElMessage.success('分享创建成功')
    emit('success', created.value)
  } finally {
    submitting.value = false
  }
}

async function copyLink() {
  const link = createdLink.value
  try {
    await navigator.clipboard.writeText(link)
    ElMessage.success('链接已复制')
  } catch {
    // 剪贴板不可用时兜底
    const input = document.createElement('textarea')
    input.value = link
    document.body.appendChild(input)
    input.select()
    document.execCommand('copy')
    document.body.removeChild(input)
    ElMessage.success('链接已复制')
  }
}

function openLink() {
  window.open('/s/' + created.value.shareCode, '_blank', 'noopener')
}
</script>

<style scoped>
.created .share-link {
  padding: 8px 12px;
  background: #f5f7fa;
  border-radius: 6px;
  font-family: Consolas, Monaco, monospace;
  word-break: break-all;
}

.target-name {
  margin-left: 8px;
  font-weight: 500;
}

.muted {
  color: #909399;
}

.hint {
  margin-left: 10px;
  font-size: 12px;
  color: #909399;
}

.option-size {
  float: right;
  margin-left: 16px;
  color: #909399;
  font-size: 12px;
}

.option-empty {
  padding: 10px;
  text-align: center;
  color: #909399;
  font-size: 13px;
}
</style>
