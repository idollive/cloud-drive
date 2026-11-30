<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getFolderTree } from '../api/folder'
import { batchMove } from '../api/file'
import { AppDialog } from './ui'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  items: { type: Array, default: () => [] }
})
const emit = defineEmits(['update:modelValue', 'success'])

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})
const treeData = ref([])
const targetId = ref(null)
const submitting = ref(false)

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return
    targetId.value = null
    try {
      const res = await getFolderTree()
      treeData.value = [{ id: 0, name: '我的文件', children: res.data || [] }]
    } catch {
      treeData.value = [{ id: 0, name: '我的文件', children: [] }]
    }
  }
)

function onSelect(node) {
  targetId.value = node.id
}

async function confirm() {
  if (targetId.value === null || !props.items.length) return
  submitting.value = true
  try {
    const ids = props.items.map((item) => item.id)
    await batchMove(ids, targetId.value)
    ElMessage.success(`已移动 ${ids.length} 个文件`)
    visible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppDialog v-model="visible" title="批量移动到" width="420px">
    <el-tree
      :data="treeData"
      node-key="id"
      highlight-current
      default-expand-all
      :expand-on-click-node="false"
      :props="{ label: 'name', children: 'children' }"
      @node-click="onSelect"
    />
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" :disabled="targetId === null" @click="confirm">
        移动到这里
      </el-button>
    </template>
  </AppDialog>
</template>