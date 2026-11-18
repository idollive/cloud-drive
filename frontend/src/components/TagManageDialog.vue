<template>
  <el-dialog
    :model-value="modelValue"
    title="标签管理"
    width="620px"
    @update:model-value="emit('update:modelValue', $event)"
    @open="load"
  >
    <div class="add-row">
      <el-input v-model="newName" maxlength="32" placeholder="新标签名称（1-32 字）" class="name-input" @keyup.enter="addTag" />
      <el-color-picker v-model="newColor" />
      <el-button type="primary" :loading="adding" @click="addTag">添加标签</el-button>
    </div>
    <div class="hint">最多可创建 50 个标签；删除标签会同时解除文件关联。</div>

    <el-table v-loading="loading" :data="tags" size="small">
      <el-table-column label="颜色" width="70">
        <template #default="{ row }">
          <span class="color-dot" :style="{ background: row.color || '#409eff' }" />
        </template>
      </el-table-column>
      <el-table-column prop="name" label="名称" min-width="160" show-overflow-tooltip />
      <el-table-column label="文件数" width="90">
        <template #default="{ row }">{{ row.fileCount === undefined || row.fileCount === null ? '-' : row.fileCount }}</template>
      </el-table-column>
      <el-table-column label="颜色修改" width="100">
        <template #default="{ row }">
          <el-color-picker :model-value="row.color || '#409eff'" size="small" @change="(value) => changeColor(row, value)" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150">
        <template #default="{ row }">
          <el-button link type="primary" @click="rename(row)">重命名</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有标签" />
      </template>
    </el-table>
  </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { createTag, deleteTag, listTags, updateTag } from '../api/tag'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue', 'changed'])

const tags = ref([])
const loading = ref(false)
const adding = ref(false)
const newName = ref('')
const newColor = ref('#409eff')

async function load() {
  loading.value = true
  try {
    const res = await listTags()
    tags.value = res.data || []
  } catch {
    tags.value = []
  } finally {
    loading.value = false
  }
}

async function addTag() {
  const name = newName.value.trim()
  if (!name) {
    ElMessage.warning('请输入标签名称')
    return
  }
  adding.value = true
  try {
    await createTag({ name, color: newColor.value })
    ElMessage.success('标签已创建')
    newName.value = ''
    await load()
    emit('changed')
  } finally {
    adding.value = false
  }
}

async function rename(row) {
  const result = await ElMessageBox.prompt('请输入新的标签名称', '重命名标签', {
    inputValue: row.name,
    inputPattern: /^\S{1,32}$/,
    inputErrorMessage: '名称需为 1-32 个字符'
  })
  const name = result.value.trim()
  if (name === row.name) return
  await updateTag(row.id, { name, color: row.color || undefined })
  ElMessage.success('标签已更新')
  await load()
  emit('changed')
}

async function changeColor(row, value) {
  if (!value || value === row.color) return
  await updateTag(row.id, { name: row.name, color: value })
  ElMessage.success('颜色已更新')
  await load()
  emit('changed')
}

async function remove(row) {
  await ElMessageBox.confirm('删除标签「' + row.name + '」？文件上的该标签关联也会移除。', '删除确认', {
    type: 'warning'
  })
  await deleteTag(row.id)
  ElMessage.success('标签已删除')
  await load()
  emit('changed')
}
</script>

<style scoped>
.add-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.name-input {
  flex: 1;
}

.hint {
  margin-bottom: 12px;
  font-size: 12px;
  color: #909399;
}

.color-dot {
  display: inline-block;
  width: 14px;
  height: 14px;
  border-radius: 50%;
}
</style>
