<template>
  <el-dialog
    :model-value="modelValue"
    :title="'版本历史 · ' + (file?.name || '')"
    width="720px"
    @update:model-value="emit('update:modelValue', $event)"
    @open="load"
  >
    <div class="hint">保留最近 10 个版本；回滚会生成新版本，下载为原文件-vN 命名。</div>
    <el-table v-loading="loading" :data="versions" size="small">
      <el-table-column label="版本" width="120">
        <template #default="{ row }">
          <span class="version-no">v{{ row.versionNo }}</span>
          <el-tag v-if="row.isCurrent" size="small" type="success" effect="plain" class="current-tag">当前</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="大小" width="100">
        <template #default="{ row }">{{ formatSize(row.size) }}</template>
      </el-table-column>
      <el-table-column prop="remark" label="说明" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" :loading="downloadingNo === row.versionNo" @click="download(row)">
            下载
          </el-button>
          <el-button v-if="!row.isCurrent" link type="primary" @click="rollback(row)">回滚</el-button>
          <el-button v-if="!row.isCurrent" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无版本记录" />
      </template>
    </el-table>
  </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteVersion, fetchVersionBlob, listVersions, rollbackVersion } from '../api/version'
import { formatSize, formatTime } from '../utils/format'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  file: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'success'])

const versions = ref([])
const loading = ref(false)
const downloadingNo = ref(null)

async function load() {
  if (!props.file?.id) return
  loading.value = true
  try {
    const res = await listVersions(props.file.id)
    versions.value = res.data || []
  } catch {
    versions.value = []
  } finally {
    loading.value = false
  }
}

function versionFileName(versionNo) {
  const name = props.file?.name || 'file'
  const dot = name.lastIndexOf('.')
  if (dot <= 0) return name + '-v' + versionNo
  return name.slice(0, dot) + '-v' + versionNo + name.slice(dot)
}

function saveBlob(blob, fileName) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

async function download(row) {
  downloadingNo.value = row.versionNo
  try {
    const blob = await fetchVersionBlob(props.file.id, row.versionNo)
    saveBlob(blob, versionFileName(row.versionNo))
  } catch (error) {
    ElMessage.error(error?.message || '下载失败')
  } finally {
    downloadingNo.value = null
  }
}

async function rollback(row) {
  await ElMessageBox.confirm(
    '回滚到 v' + row.versionNo + ' 会生成新版本并覆盖当前内容，确定继续？',
    '回滚确认',
    { type: 'warning' }
  )
  await rollbackVersion(props.file.id, row.versionNo)
  ElMessage.success('已回滚到 v' + row.versionNo)
  await load()
  emit('success')
}

async function remove(row) {
  await ElMessageBox.confirm('删除 v' + row.versionNo + ' 的版本记录？该操作不可恢复。', '删除确认', {
    type: 'warning'
  })
  await deleteVersion(props.file.id, row.versionNo)
  ElMessage.success('版本已删除')
  await load()
}
</script>

<style scoped>
.hint {
  margin-bottom: 12px;
  font-size: 12px;
  color: #909399;
}

.version-no {
  font-weight: 500;
}

.current-tag {
  margin-left: 6px;
}
</style>
