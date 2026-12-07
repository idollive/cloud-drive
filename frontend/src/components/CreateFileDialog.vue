<template>
  <AppDialog
    :model-value="modelValue"
    title="新建文件"
    :close-on-click-modal="false"
    @update:model-value="(value) => emit('update:modelValue', value)"
    @closed="reset"
  >
    <el-form label-position="top" @submit.prevent>
      <el-form-item label="文件类型">
        <el-radio-group v-model="type" :disabled="creating">
          <el-radio-button value="md">Markdown (.md)</el-radio-button>
          <el-radio-button value="txt">纯文本 (.txt)</el-radio-button>
          <el-radio-button value="csv">CSV (.csv)</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="文件名">
        <el-input
          v-model="name"
          :disabled="creating"
          maxlength="100"
          placeholder="输入名称，未带扩展名时自动追加所选类型"
          @keyup.enter="submit"
        >
          <template #append v-if="finalExt">{{ finalExt }}</template>
        </el-input>
        <div class="name-hint">将保存为：{{ previewName }}</div>
      </el-form-item>
      <el-form-item label="内容（可留空，稍后可在线编辑）">
        <el-input
          v-model="content"
          type="textarea"
          :rows="10"
          :disabled="creating"
          placeholder="直接输入文件内容，支持留空"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="creating" @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="creating" @click="submit">创建并保存</el-button>
    </template>
  </AppDialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createFile } from '../api/file'
import { AppDialog } from './ui'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  folderId: { type: Number, default: 0 }
})
const emit = defineEmits(['update:modelValue', 'success'])

const type = ref('md')
const name = ref('')
const content = ref('')
const creating = ref(false)

/** 用户已自行输入 md/txt/csv 扩展名时不重复追加。 */
const finalExt = computed(() => (/\.(md|txt|csv)$/i.test(name.value.trim()) ? '' : '.' + type.value))
const previewName = computed(() => {
  const trimmed = name.value.trim()
  const base = trimmed || '未命名'
  return finalExt.value ? base + finalExt.value : trimmed || `未命名.${type.value}`
})

function reset() {
  type.value = 'md'
  name.value = ''
  content.value = ''
  creating.value = false
}

async function submit() {
  const trimmed = name.value.trim()
  if (!trimmed) {
    ElMessage.warning('请输入文件名')
    return
  }
  creating.value = true
  try {
    const finalName = finalExt.value ? trimmed + finalExt.value : trimmed
    const { data } = await createFile({
      name: finalName,
      folderId: props.folderId,
      content: content.value
    })
    emit('update:modelValue', false)
    emit('success', data)
  } catch {
    // 错误提示由 request 拦截器统一 toast，这里仅终止流程
  } finally {
    creating.value = false
  }
}
</script>

<style scoped>
.name-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--cd-color-ink-muted);
}
</style>
