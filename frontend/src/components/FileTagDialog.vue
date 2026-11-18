<template>
  <el-dialog
    :model-value="modelValue"
    :title="'设置标签 · ' + (file?.name || '')"
    width="560px"
    @update:model-value="emit('update:modelValue', $event)"
    @open="load"
  >
    <el-select v-model="selectedIds" multiple filterable clearable placeholder="选择标签（最多 10 个）" style="width: 100%">
      <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="Number(tag.id)">
        <span class="dot" :style="{ background: tag.color || '#409eff' }" />
        <span>{{ tag.name }}</span>
      </el-option>
    </el-select>

    <div class="create-row">
      <el-input v-model="newName" maxlength="32" placeholder="新建标签名称" class="name-input" @keyup.enter="createAndSelect" />
      <el-color-picker v-model="newColor" />
      <el-button :loading="creating" @click="createAndSelect">新建并选中</el-button>
    </div>
    <div class="hint">一个文件最多 10 个标签；标签属于当前账号。</div>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createTag, listTags, setFileTags } from '../api/tag'
import { getFile } from '../api/file'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  file: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'success'])

const tags = ref([])
const selectedIds = ref([])
const loading = ref(false)
const saving = ref(false)
const creating = ref(false)
const newName = ref('')
const newColor = ref('#409eff')

async function load() {
  if (!props.file?.id) return
  loading.value = true
  try {
    const [tagRes, fileRes] = await Promise.all([listTags(), getFile(props.file.id)])
    tags.value = tagRes.data || []
    selectedIds.value = (fileRes.data?.tags || []).map((item) => Number(item.id))
  } catch {
    tags.value = []
    selectedIds.value = []
  } finally {
    loading.value = false
  }
}

async function createAndSelect() {
  const name = newName.value.trim()
  if (!name) {
    ElMessage.warning('请输入标签名称')
    return
  }
  creating.value = true
  try {
    const res = await createTag({ name, color: newColor.value })
    const tag = res.data
    newName.value = ''
    await load()
    const tagId = tag?.id === undefined || tag?.id === null ? null : Number(tag.id)
    if (tagId !== null && !selectedIds.value.includes(tagId)) {
      selectedIds.value.push(tagId)
    }
    ElMessage.success('标签已创建')
  } finally {
    creating.value = false
  }
}

async function save() {
  if (selectedIds.value.length > 10) {
    ElMessage.warning('一个文件最多 10 个标签')
    return
  }
  saving.value = true
  try {
    await setFileTags(props.file.id, { tagIds: selectedIds.value })
    ElMessage.success('标签已保存')
    emit('update:modelValue', false)
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.dot {
  display: inline-block;
  width: 10px;
  height: 10px;
  margin-right: 8px;
  border-radius: 50%;
  vertical-align: middle;
}

.create-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
}

.name-input {
  flex: 1;
}

.hint {
  margin-top: 8px;
  font-size: 12px;
  color: #909399;
}
</style>
