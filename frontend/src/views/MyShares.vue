<template>
  <div class="page">
    <AppPageHeader title="我的分享" subtitle="集中管理分享链接、权限与访问记录">
      <template #back>
        <el-button text :icon="ArrowLeft" @click="router.push('/')">返回我的文件</el-button>
      </template>
      <el-button :icon="Refresh" @click="refresh">刷新</el-button>
      <AppButton type="primary" :icon="Plus" @click="createVisible = true">创建分享</AppButton>
    </AppPageHeader>

    <div class="content" id="main-content" tabindex="-1">
      <el-card shadow="never" class="shares-card">
        <AppErrorState v-if="loadError" :message="loadError" @retry="load" />
        <AppSkeleton v-else-if="loading && !records.length" :rows="7" />
        <AppTable v-else wide v-loading="loading" :data="records" row-key="id">
          <el-table-column label="分享码" width="120">
            <template #default="{ row }">
              <el-button link type="primary" @click="openShare(row)">{{ row.shareCode }}</el-button>
            </template>
          </el-table-column>
          <el-table-column label="目标" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tag size="small" :type="row.targetType === 2 ? 'warning' : 'info'" effect="plain" class="target-tag">
                {{ row.targetType === 2 ? '文件夹' : '文件' }}
              </el-tag>
              <span>{{ row.fileName || '目标已删除' }}</span>
              <span v-if="row.fileSize !== null && row.fileSize !== undefined" class="muted">
                （{{ formatSize(row.fileSize) }}）
              </span>
            </template>
          </el-table-column>
          <el-table-column label="权限" width="100">
            <template #default="{ row }">{{ permissionText(row.permission) }}</template>
          </el-table-column>
          <el-table-column label="有效期" width="160">
            <template #default="{ row }">
              {{ row.expireTime ? formatTime(row.expireTime) : '永久有效' }}
            </template>
          </el-table-column>
          <el-table-column label="访问 / 下载" width="110">
            <template #default="{ row }">
              {{ row.visitCount || 0 }} / {{ row.downloadCount || 0 }}
              <span v-if="row.maxDownloads > 0" class="muted">（限 {{ row.maxDownloads }}）</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="statusOf(row).type" effect="plain">{{ statusOf(row).text }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="320" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="copyLink(row)">复制链接</el-button>
              <el-button link type="primary" @click="showDetail(row)">详情</el-button>
              <el-button link type="primary" @click="openShare(row)">打开</el-button>
              <el-button v-if="row.status === 1" link type="danger" @click="cancel(row)">取消</el-button>
              <el-button v-if="canDelete(row)" link type="danger" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <AppEmpty description="还没有创建分享" art="shares">
              <AppButton type="primary" @click="createVisible = true">创建分享</AppButton>
            </AppEmpty>
          </template>
        </AppTable>

        <div class="pager">
          <el-pagination
            v-model:current-page="page"
            v-model:page-size="size"
            :total="total"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="load"
            @size-change="handleSizeChange"
          />
        </div>
      </el-card>
    </div>

    <ShareCreateDialog v-model="createVisible" @success="refresh" />

    <el-drawer v-model="detailVisible" title="分享详情" size="640px" @open="loadDetail">
      <div v-loading="detailLoading" class="drawer-body">
        <AppErrorState v-if="detailError" :message="detailError" @retry="loadDetail" />
        <template v-if="detail">
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="分享码">{{ detail.shareCode }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag size="small" :type="statusOf(detail).type" effect="plain">{{ statusOf(detail).text }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="目标" :span="2">
              {{ detail.fileName || '-' }}
              <span v-if="detail.fileSize !== null && detail.fileSize !== undefined" class="muted">
                （{{ formatSize(detail.fileSize) }}）
              </span>
            </el-descriptions-item>
            <el-descriptions-item label="权限">{{ permissionText(detail.permission) }}</el-descriptions-item>
            <el-descriptions-item label="提取码">{{ detail.hasExtractCode ? '有' : '无' }}</el-descriptions-item>
            <el-descriptions-item label="有效期">
              {{ detail.expireTime ? formatTime(detail.expireTime) : '永久有效' }}
            </el-descriptions-item>
            <el-descriptions-item label="下载上限">
              {{ detail.maxDownloads > 0 ? detail.maxDownloads : '不限' }}
            </el-descriptions-item>
            <el-descriptions-item label="访问次数">{{ detail.visitCount || 0 }}</el-descriptions-item>
            <el-descriptions-item label="下载次数">{{ detail.downloadCount || 0 }}</el-descriptions-item>
            <el-descriptions-item label="分享链接" :span="2">
              <span class="link-text">{{ shareLink(detail) }}</span>
              <el-button link type="primary" @click="copyLink(detail)">复制</el-button>
            </el-descriptions-item>
          </el-descriptions>

          <div class="log-title">最近访问记录</div>
          <el-table :data="detail.recentLogs || []" size="small" max-height="360">
            <el-table-column label="时间" width="170">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column prop="action" label="动作" width="90" />
            <el-table-column label="结果" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.success ? 'success' : 'danger'" effect="plain">
                  {{ row.success ? '成功' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="visitorIp" label="访客 IP" width="140" show-overflow-tooltip />
            <el-table-column prop="userAgent" label="User-Agent" min-width="160" show-overflow-tooltip />
            <template #empty>
              <el-empty description="暂无访问记录" :image-size="60" />
            </template>
          </el-table>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Plus, Refresh } from '@element-plus/icons-vue'
import { cancelShare, deleteShare, getShareDetail, listShares } from '../api/share'
import { formatSize, formatTime } from '../utils/format'
import { AppButton, AppEmpty, AppErrorState, AppPageHeader, AppSkeleton, AppTable } from '../components/ui'
import ShareCreateDialog from '../components/ShareCreateDialog.vue'

const router = useRouter()

const loading = ref(false)
const loadError = ref('')
const records = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const createVisible = ref(false)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detail = ref(null)
const detailId = ref(null)

function permissionText(permission) {
  return { PREVIEW: '仅预览', DOWNLOAD: '可下载', UPLOAD: '可上传' }[permission] || permission || '-'
}

function isExpired(row) {
  if (!row.expireTime) return false
  const time = String(row.expireTime).replace(' ', 'T')
  return new Date(time).getTime() < Date.now()
}

function statusOf(row) {
  if (row.status === 0) return { text: '已取消', type: 'info' }
  if (row.status === 2) return { text: '已过期', type: 'warning' }
  if (isExpired(row)) return { text: '已过期', type: 'warning' }
  return { text: '有效', type: 'success' }
}

function shareLink(row) {
  return window.location.origin + '/s/' + row.shareCode
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await listShares({ page: page.value, size: size.value })
    records.value = res.data?.records || []
    total.value = res.data?.total || 0
  } catch (error) {
    records.value = []
    total.value = 0
    loadError.value = error?.message || '分享列表加载失败'
  } finally {
    loading.value = false
  }
}

function refresh() {
  page.value = 1
  load()
}

function handleSizeChange() {
  page.value = 1
  load()
}

async function copyLink(row) {
  const link = shareLink(row)
  try {
    await navigator.clipboard.writeText(link)
    ElMessage.success('分享链接已复制')
  } catch {
    const input = document.createElement('textarea')
    input.value = link
    document.body.appendChild(input)
    input.select()
    document.execCommand('copy')
    document.body.removeChild(input)
    ElMessage.success('分享链接已复制')
  }
}

function openShare(row) {
  window.open('/s/' + row.shareCode, '_blank', 'noopener')
}

async function cancel(row) {
  await ElMessageBox.confirm('取消后分享链接立即失效，确定取消分享「' + row.shareCode + '」？', '取消分享', {
    type: 'warning'
  })
  await cancelShare(row.id)
  ElMessage.success('分享已取消')
  await load()
}

function canDelete(row) {
  // 仅已取消(0)/已过期(2)可删除进回收站，状态值与后端枚举保持一致
  return row.status === 0 || row.status === 2
}

async function remove(row) {
  await ElMessageBox.confirm(
    '删除后该分享将移入回收站，可在回收站恢复。确定删除分享「' + row.shareCode + '」？',
    '删除分享',
    { type: 'warning' }
  )
  await deleteShare(row.id)
  ElMessage.success('已移入回收站')
  await load()
}

async function showDetail(row) {
  detailId.value = row.id
  detail.value = null
  detailVisible.value = true
}

async function loadDetail() {
  if (!detailId.value) return
  detailLoading.value = true
  detailError.value = ''
  try {
    const res = await getShareDetail(detailId.value)
    detail.value = res.data || null
  } catch (error) {
    detail.value = null
    detailError.value = error?.message || '分享详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

load()
</script>

<style scoped>
.page {
  min-height: 100%;
  background: #f5f7fa;
}

.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 60px;
  padding: 0 24px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
}

.topbar .left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.topbar .title {
  font-size: 17px;
  font-weight: 600;
}

.topbar .right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.content {
  padding: 20px;
}

.target-tag {
  margin-right: 6px;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.load-alert {
  margin-bottom: 12px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

.link-text {
  word-break: break-all;
  color: #606266;
}

.log-title {
  margin: 18px 0 10px;
  font-size: 14px;
  font-weight: 600;
}

/* F1/F5: token-driven page shell and responsive drawer/table. */
.page {
  min-height: 100dvh;
  background: var(--cd-color-bg);
}

.content {
  width: min(var(--cd-content-max), 100%);
  margin: 0 auto;
  padding: var(--cd-space-5);
}

.shares-card {
  border-radius: var(--cd-radius-lg);
}

.drawer-body {
  min-height: 180px;
  padding-bottom: var(--cd-space-4);
}

:deep(.el-drawer) {
  max-width: 100vw;
}

@media (max-width: 768px) {
  .content {
    padding: var(--cd-space-3);
  }

  :deep(.el-drawer) {
    width: 100% !important;
  }

  .pager :deep(.el-pagination__sizes) {
    display: none;
  }
}
</style>
