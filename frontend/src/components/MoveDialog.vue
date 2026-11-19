<template>
  <el-dialog
    :model-value="modelValue"
    :title="mode === 'copy' ? '复制到' : '移动到'"
    width="420px"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-tree
      ref="treeRef"
      :data="treeData"
      node-key="id"
      highlight-current
      default-expand-all
      :expand-on-click-node="false"
      :props="{ label: 'name', children: 'children' }"
      @node-click="onSelect"
    />
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" :disabled="targetId === null" @click="confirm">
        {{ mode === 'copy' ? '复制到这里' : '移动到这里' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getFolderTree, moveFolder } from '../api/folder'
import { copyFile, moveFile } from '../api/file'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  type: { type: String, default: 'file' },
  mode: { type: String, default: 'move' },
  item: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'success'])

const treeRef = ref(null)
const treeData = ref([])
const targetId = ref(null)
const submitting = ref(false)

function findNode(nodes, id) {
  for (const node of nodes) {
    if (node.id === id) return node
    const hit = findNode(node.children || [], id)
    if (hit) return hit
  }
  return null
}

watch(
  () => props.modelValue,
  async (value) => {
    if (!value) return
    targetId.value = null
    try {
      const res = await getFolderTree()
      const root = { id: 0, name: '我的文件', children: res.data || [] }
      if (props.type === 'folder' && props.item) {
        const subtree = findNode(root.children, props.item.id)
        if (subtree) {
          markDisabled(subtree)
        }
      }
      treeData.value = [root]
    } catch {
      treeData.value = [{ id: 0, name: '我的文件', children: [] }]
    }
  }
)

function markDisabled(node) {
  node.disabled = true
  ;(node.children || []).forEach(markDisabled)
}

function onSelect(node) {
  if (node.disabled) return
  targetId.value = node.id
}

async function confirm() {
  if (targetId.value === null || !props.item) return
  submitting.value = true
  try {
    if (props.mode === 'copy') {
      await copyFile(props.item.id, targetId.value)
    } else if (props.type === 'folder') {
      await moveFolder(props.item.id, targetId.value)
    } else {
      await moveFile(props.item.id, targetId.value)
    }
    ElMessage.success(props.mode === 'copy' ? '复制成功' : '移动成功')
    emit('update:modelValue', false)
    emit('success')
  } finally {
    submitting.value = false
  }
}
</script>
