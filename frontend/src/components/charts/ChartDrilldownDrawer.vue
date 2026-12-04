<template>
  <el-drawer
    :model-value="modelValue"
    :title="title"
    size="560px"
    @update:model-value="$emit('update:modelValue', $event)"
  >
    <div class="drill-body">
      <AppErrorState v-if="error" :message="error" @retry="$emit('retry')" />
      <AppSkeleton v-else-if="loading && !rows.length" :rows="6" />
      <template v-else>
        <div v-if="rows.length" class="drill-table-wrap">
          <table class="drill-table">
            <caption class="sr-only">{{ title }}，最多 {{ limit }} 条</caption>
            <thead v-if="kind === 'file'">
              <tr>
                <th scope="col">文件</th>
                <th scope="col" class="num">大小</th>
                <th v-if="showOwner" scope="col">归属</th>
                <th scope="col">创建时间</th>
              </tr>
            </thead>
            <thead v-else>
              <tr>
                <th scope="col">分享码</th>
                <th v-if="showOwner" scope="col">分享者</th>
                <th scope="col">状态</th>
                <th scope="col" class="num">下载</th>
              </tr>
            </thead>
            <tbody v-if="kind === 'file'">
              <tr v-for="row in rows" :key="row.id">
                <th scope="row" :title="row.name">{{ row.name }}</th>
                <td class="num">{{ formatSize(row.size) }}</td>
                <td v-if="showOwner" class="owner" :title="row.username || '未知账号'">{{ row.username || '未知账号' }}</td>
                <td class="time">{{ formatTime(row.createTime) }}</td>
              </tr>
            </tbody>
            <tbody v-else>
              <tr v-for="row in rows" :key="row.id">
                <th scope="row">{{ row.shareCode }}</th>
                <td v-if="showOwner" class="owner" :title="row.username || '未知账号'">{{ row.username || '未知账号' }}</td>
                <td>{{ shareStatusText(row) }}</td>
                <td class="num">{{ row.downloadCount || 0 }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="drill-empty">
          <EmptyArt :variant="kind === 'file' ? 'files' : 'shares'" :size="120" />
          <p>没有符合条件的记录</p>
        </div>
        <p v-if="rows.length" class="drill-note">最多展示前 {{ limit }} 条，可返回列表继续筛选。</p>
      </template>
    </div>
  </el-drawer>
</template>

<script setup>
import { AppErrorState, AppSkeleton } from '../ui'
import EmptyArt from './EmptyArt.vue'
import { formatSize, formatTime } from '../../utils/format'

defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '明细' },
  kind: { type: String, default: 'file' },
  rows: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  limit: { type: Number, default: 50 },
  showOwner: { type: Boolean, default: true }
})

defineEmits(['update:modelValue', 'retry'])

function shareStatusText(row) {
  if (row.status === 0) return '已取消'
  if (row.status === 2) return '已过期'
  if (row.expireTime && new Date(String(row.expireTime).replace(' ', 'T')).getTime() < Date.now()) return '已过期'
  return '有效'
}
</script>

<style scoped>
.drill-body {
  display: flex;
  flex-direction: column;
  gap: var(--cd-space-3);
}

.drill-table-wrap {
  overflow-x: auto;
}

.drill-table {
  width: 100%;
  font-size: 12px;
  border-collapse: collapse;
}

.drill-table th,
.drill-table td {
  padding: 8px 10px;
  text-align: left;
  white-space: nowrap;
  border-bottom: 1px solid var(--cd-color-border);
}

.drill-table thead th {
  color: var(--cd-color-ink-muted);
  font-weight: 600;
  background: var(--cd-color-surface-muted);
}

.drill-table tbody th {
  max-width: 180px;
  overflow: hidden;
  color: var(--cd-color-ink-soft);
  font-weight: 500;
  text-overflow: ellipsis;
}

.drill-table .num {
  font-family: var(--cd-font-mono);
  font-variant-numeric: tabular-nums;
  text-align: right;
}

.drill-table .time {
  font-family: var(--cd-font-mono);
  font-variant-numeric: tabular-nums;
  color: var(--cd-color-ink-muted);
}

.drill-table .owner {
  max-width: 92px;
  overflow: hidden;
  text-overflow: ellipsis;
}

@media (max-width: 600px) {
  .drill-table {
    font-size: 11px;
  }

  .drill-table th,
  .drill-table td {
    padding: 6px;
  }

  .drill-table tbody th {
    max-width: 118px;
  }

  .drill-table .owner {
    max-width: 64px;
  }

  .drill-table .time {
    width: 78px;
    font-size: 10px;
    line-height: 1.5;
    white-space: normal;
  }
}

.drill-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--cd-space-2);
  padding: var(--cd-space-6) 0;
}

.drill-empty p {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 13px;
}

.drill-note {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 11px;
}
</style>