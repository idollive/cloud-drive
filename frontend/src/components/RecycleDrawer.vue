<template>
  <el-drawer
    :model-value="modelValue"
    title="回收站"
    size="640px"
    @update:model-value="emit('update:modelValue', $event)"
    @open="load"
  >
    <div class="toolbar">
      <el-button :disabled="!selected.length" @click="restore">恢复</el-button>
      <el-button type="danger" plain :disabled="!selected.length" @click="purge">彻底删除</el-button>
      <el-button text type="danger" @click="empty">清空回收站</el-button>
      <span class="tip">删除的文件可在回收站恢复，彻底删除后不可找回</span>
    </div>
    <AppErrorState v-if="loadError" :message="loadError" @retry="load" />
    <AppSkeleton v-else-if="loading && !items.length" :rows="5" />
    <AppTable
      v-else
      v-loading="loading"
      :data="items"
      @selection-change="(rows) => (selected = rows)"
    >
      <el-table-column type="selection" width="44" />
      <el-table-column prop="name" label="名称" min-width="200" show-overflow-tooltip />
      <el-table-column label="类型" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="typeTag(row.type)" effect="plain">
            {{ typeText(row.type) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="大小" width="100">
        <template #default="{ row }">{{ row.type === 'file' ? formatSize(row.size) : '-' }}</template>
      </el-table-column>
      <el-table-column label="删除时间" width="170">
        <template #default="{ row }">{{ formatTime(row.deletedTime) }}</template>
      </el-table-column>
      <template #empty>
        <AppEmpty description="回收站为空" :image-size="56" />
      </template>
    </AppTable>
    <div class="pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>
  </el-drawer>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { emptyRecycle, listRecycle, purgeRecycle, restoreRecycle } from '../api/recycle'
import { formatSize, formatTime } from '../utils/format'
import { AppEmpty, AppErrorState, AppSkeleton, AppTable } from './ui'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue', 'success'])

const items = ref([])
const selected = ref([])
const loading = ref(false)
const loadError = ref('')
const page = ref(1)
const size = ref(10)
const total = ref(0)

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await listRecycle({ page: page.value, size: size.value })
    items.value = res.data?.records || []
    total.value = res.data?.total || 0
  } catch (error) {
    items.value = []
    total.value = 0
    loadError.value = error?.message || '回收站加载失败'
  } finally {
    loading.value = false
  }
}

function typeText(type) {
  return { file: '文件', folder: '文件夹', share: '分享' }[type] || type
}

function typeTag(type) {
  return { file: 'info', folder: 'warning', share: 'success' }[type] || 'info'
}

function groupByType(rows) {
  const groups = { file: [], folder: [], share: [] }
  rows.forEach((row) => {
    if (groups[row.type]) groups[row.type].push(row.id)
  })
  return groups
}

async function restore() {
  const groups = groupByType(selected.value)
  for (const type of Object.keys(groups)) {
    if (groups[type].length) {
      await restoreRecycle({ ids: groups[type], type })
    }
  }
  ElMessage.success('已恢复')
  selected.value = []
  await load()
  emit('success')
}

async function purge() {
  await ElMessageBox.confirm('彻底删除后不可找回，确定继续？', '警告', { type: 'warning' })
  const groups = groupByType(selected.value)
  for (const type of Object.keys(groups)) {
    if (groups[type].length) {
      await purgeRecycle({ ids: groups[type], type })
    }
  }
  ElMessage.success('已彻底删除')
  selected.value = []
  await load()
  emit('success')
}

async function empty() {
  await ElMessageBox.confirm('清空回收站将彻底删除全部内容，确定继续？', '警告', { type: 'warning' })
  await emptyRecycle()
  ElMessage.success('回收站已清空')
  await load()
  emit('success')
}
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.tip {
  margin-left: auto;
  font-size: 12px;
  color: #909399;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

.tip {
  color: var(--cd-color-ink-muted);
}

.toolbar {
  flex-wrap: wrap;
}

:deep(.el-drawer) {
  max-width: 100vw;
}

@media (max-width: 600px) {
  .toolbar .tip {
    width: 100%;
    margin-left: 0;
  }

  :deep(.el-drawer) {
    width: 100% !important;
  }
}
</style>
