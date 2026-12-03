<template>
  <div class="page">
    <AppPageHeader title="系统管理" subtitle="用户、分享、日志与系统配置">
      <template #back>
        <el-button text :icon="ArrowLeft" @click="router.push('/')">返回我的文件</el-button>
      </template>
      <el-button :icon="Refresh" @click="refreshAll">刷新</el-button>
    </AppPageHeader>

    <el-result v-if="!isAdmin" icon="warning" title="无权访问" sub-title="仅管理员可访问系统管理">
      <template #extra>
        <el-button type="primary" @click="router.push('/')">返回首页</el-button>
      </template>
    </el-result>

    <div v-else class="content" id="main-content" tabindex="-1">
      <el-card shadow="never">
        <el-tabs v-model="activeTab" @tab-change="onTabChange">
          <!-- 用户管理 -->
          <el-tab-pane label="用户管理" name="users">
            <div class="filter-row">
              <el-input
                v-model="userSearch"
                placeholder="搜索用户名 / 昵称"
                aria-label="搜索用户名或昵称"
                clearable
                class="filter-input"
                @keyup.enter="loadUsers(1)"
                @clear="loadUsers(1)"
              />
              <el-button type="primary" @click="loadUsers(1)">查询</el-button>
            </div>
            <AppErrorState v-if="usersError" :message="usersError" @retry="loadUsers()" />
            <AppSkeleton v-else-if="usersLoading && !users.length" :rows="6" />
            <AppTable v-else wide v-loading="usersLoading" :data="users" size="small">
              <el-table-column prop="id" label="ID" width="70" />
              <el-table-column prop="username" label="用户名" width="140" show-overflow-tooltip />
              <el-table-column prop="nickname" label="昵称" width="140" show-overflow-tooltip />
              <el-table-column prop="email" label="邮箱" min-width="160" show-overflow-tooltip />
              <el-table-column label="角色" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.role === 'ADMIN' ? 'danger' : 'info'" effect="plain">
                    {{ row.role === 'ADMIN' ? '管理员' : '普通用户' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'" effect="plain">
                    {{ row.status === 1 ? '启用' : '禁用' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="配额（已用 / 总量）" width="190">
                <template #default="{ row }">
                  {{ formatSize(row.usedBytes) }} / {{ formatSize(row.quotaBytes) }}
                </template>
              </el-table-column>
              <el-table-column label="最后登录" width="170">
                <template #default="{ row }">{{ formatTime(row.lastLoginTime) }}</template>
              </el-table-column>
              <el-table-column label="注册时间" width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="230" fixed="right">
                <template #default="{ row }">
                  <el-button link :type="row.status === 1 ? 'danger' : 'success'" @click="toggleStatus(row)">
                    {{ row.status === 1 ? '禁用' : '启用' }}
                  </el-button>
                  <el-button link type="primary" @click="adjustQuota(row)">调整配额</el-button>
                  <el-button link type="primary" @click="resetPassword(row)">重置密码</el-button>
                </template>
              </el-table-column>
              <template #empty>
                <el-empty description="暂无用户" :image-size="60" />
              </template>
            </AppTable>
            <div class="pager">
              <el-pagination
                v-model:current-page="usersPage"
                v-model:page-size="usersSize"
                :total="usersTotal"
                :page-sizes="[10, 20, 50]"
                layout="total, sizes, prev, pager, next"
                @current-change="loadUsers()"
                @size-change="loadUsers(1)"
              />
            </div>
          </el-tab-pane>

          <!-- 分享管理 -->
          <el-tab-pane label="分享管理" name="shares">
            <div class="filter-row">
              <el-input
                v-model="shareKeyword"
                placeholder="搜索分享码"
                aria-label="搜索分享码"
                clearable
                class="filter-input"
                @keyup.enter="loadShares(1)"
                @clear="loadShares(1)"
              />
              <el-select
                v-model="shareStatus"
                clearable
                placeholder="状态"
                aria-label="分享状态"
                class="status-select"
                @change="loadShares(1)"
              >
                <el-option label="有效" :value="1" />
                <el-option label="已取消" :value="0" />
                <el-option label="已过期" :value="2" />
              </el-select>
              <el-button type="primary" @click="loadShares(1)">查询</el-button>
            </div>
            <AppErrorState v-if="sharesError" :message="sharesError" @retry="loadShares()" />
            <AppSkeleton v-else-if="sharesLoading && !shares.length" :rows="6" />
            <AppTable v-else wide v-loading="sharesLoading" :data="shares" size="small">
              <el-table-column prop="id" label="ID" width="70" />
              <el-table-column prop="shareCode" label="分享码" width="130" />
              <el-table-column prop="username" label="分享者" width="130" show-overflow-tooltip>
                <template #default="{ row }">{{ row.username || ('#' + row.userId) }}</template>
              </el-table-column>
              <el-table-column label="目标类型" width="90">
                <template #default="{ row }">{{ row.targetType === 2 ? '文件夹' : '文件' }}</template>
              </el-table-column>
              <el-table-column label="权限" width="90">
                <template #default="{ row }">{{ permissionText(row.permission) }}</template>
              </el-table-column>
              <el-table-column label="提取码" width="80">
                <template #default="{ row }">{{ row.hasExtractCode ? '有' : '无' }}</template>
              </el-table-column>
              <el-table-column label="访问 / 下载" width="120">
                <template #default="{ row }">{{ row.visitCount || 0 }} / {{ row.downloadCount || 0 }}</template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="shareStatusOf(row).type" effect="plain">{{ shareStatusOf(row).text }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="过期时间" width="170">
                <template #default="{ row }">{{ row.expireTime ? formatTime(row.expireTime) : '永久' }}</template>
              </el-table-column>
              <el-table-column label="创建时间" width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="110" fixed="right">
                <template #default="{ row }">
                  <el-button v-if="row.status === 1" link type="danger" @click="cancelShareRow(row)">强制取消</el-button>
                  <span v-else class="muted">-</span>
                </template>
              </el-table-column>
              <template #empty>
                <el-empty description="暂无分享" :image-size="60" />
              </template>
            </AppTable>
            <div class="pager">
              <el-pagination
                v-model:current-page="sharesPage"
                v-model:page-size="sharesSize"
                :total="sharesTotal"
                :page-sizes="[10, 20, 50]"
                layout="total, sizes, prev, pager, next"
                @current-change="loadShares()"
                @size-change="loadShares(1)"
              />
            </div>
          </el-tab-pane>

          <!-- 操作日志 -->
          <el-tab-pane label="操作日志" name="logs">
            <div class="filter-row wrap">
              <el-input-number
                v-model="logUserId"
                :min="1"
                :controls="false"
                placeholder="用户 ID"
                aria-label="用户 ID"
                class="id-input"
              />
              <el-select
                v-model="logModule"
                clearable
                filterable
                allow-create
                placeholder="模块"
                aria-label="日志模块"
                class="status-select"
              >
                <el-option v-for="item in moduleOptions" :key="item" :label="item" :value="item" />
              </el-select>
              <el-date-picker
                v-model="logTimeRange"
                type="datetimerange"
                range-separator="至"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                value-format="YYYY-MM-DD HH:mm:ss"
                aria-label="日志时间范围"
                class="time-range"
              />
              <el-button type="primary" @click="loadLogs(1)">查询</el-button>
              <el-button @click="resetLogFilter">重置</el-button>
            </div>
            <AppErrorState v-if="logsError" :message="logsError" @retry="loadLogs()" />
            <AppSkeleton v-else-if="logsLoading && !logs.length" :rows="6" />
            <AppTable v-else wide v-loading="logsLoading" :data="logs" size="small">
              <el-table-column prop="id" label="ID" width="70" />
              <el-table-column prop="username" label="用户" width="120" show-overflow-tooltip>
                <template #default="{ row }">{{ row.username || ('#' + row.userId) }}</template>
              </el-table-column>
              <el-table-column prop="module" label="模块" width="100" />
              <el-table-column prop="action" label="动作" width="120" show-overflow-tooltip />
              <el-table-column label="对象" width="150" show-overflow-tooltip>
                <template #default="{ row }">
                  {{ row.targetType || '-' }}{{ row.targetId ? '#' + row.targetId : '' }}
                </template>
              </el-table-column>
              <el-table-column prop="detail" label="详情" min-width="160" show-overflow-tooltip />
              <el-table-column prop="ip" label="IP" width="140" show-overflow-tooltip />
              <el-table-column label="时间" width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
              <template #empty>
                <el-empty description="暂无日志" :image-size="60" />
              </template>
            </AppTable>
            <div class="pager">
              <el-pagination
                v-model:current-page="logsPage"
                v-model:page-size="logsSize"
                :total="logsTotal"
                :page-sizes="[10, 20, 50]"
                layout="total, sizes, prev, pager, next"
                @current-change="loadLogs()"
                @size-change="loadLogs(1)"
              />
            </div>
          </el-tab-pane>

          <!-- 数据统计 -->
          <el-tab-pane label="数据统计" name="stats">
            <AppErrorState v-if="statsError" :message="statsError" @retry="loadStats()" />
            <AppSkeleton v-else-if="statsLoading && !stats" :rows="7" />
            <section v-else v-loading="statsLoading" class="stats-dashboard" aria-labelledby="stats-heading">
              <header class="stats-head">
                <div>
                  <h2 id="stats-heading">全站数据概览</h2>
                  <p class="stats-sub">容量、分享与使用情况的累计快照</p>
                </div>
                <p v-if="statsUpdatedAt" class="stats-stamp">更新于 {{ statsUpdatedAt }}</p>
              </header>

              <div class="stats-body">
                <section class="storage-block">
                  <p class="block-label">文件总容量</p>
                  <p class="storage-value">
                    {{ statValues.fileSizeTotal == null ? '—' : formatSize(statValues.fileSizeTotal) }}
                  </p>
                  <div class="ladder-row">
                    <span class="ladder-caption">容量量级</span>
                    <div class="unit-ladder" aria-hidden="true">
                      <span
                        v-for="(unit, index) in unitLevels"
                        :key="unit"
                        class="unit-tick"
                        :class="{ 'is-active': index === derived.magnitude }"
                      >
                        {{ unit }}
                      </span>
                    </div>
                  </div>
                  <p class="block-note">
                    共 <strong>{{ formatCount(statValues.fileCount) }}</strong> 个文件 · 平均每个文件
                    {{ derived.avgFileSize }}
                  </p>
                </section>

                <section class="share-block" aria-labelledby="share-heading">
                  <div class="block-row">
                    <h3 id="share-heading" class="block-label">分享有效性</h3>
                    <span class="block-figure">
                      {{ formatCount(statValues.activeShareCount) }} / {{ formatCount(statValues.shareCount) }}
                    </span>
                  </div>
                  <div
                    class="split-bar"
                    role="img"
                    :aria-label="`有效分享 ${formatCount(statValues.activeShareCount)} 个，共 ${formatCount(statValues.shareCount)} 个，占比 ${derived.activeRate}%`"
                  >
                    <span class="split-fill" :style="{ width: derived.activeRate + '%' }"></span>
                  </div>
                  <ul class="split-legend">
                    <li>
                      <span class="dot dot-active" aria-hidden="true"></span>
                      有效分享
                      <span class="split-value">{{ formatCount(statValues.activeShareCount) }} 个 · {{ derived.activeRate }}%</span>
                    </li>
                    <li>
                      <span class="dot" aria-hidden="true"></span>
                      已失效
                      <span class="split-value">{{ formatCount(derived.failedShareCount) }} 个 · {{ derived.failedRate }}%</span>
                    </li>
                  </ul>
                  <p class="block-note">平均每个分享被下载 {{ derived.avgDownloads }} 次</p>
                </section>
              </div>

              <dl class="stats-index">
                <div class="index-item">
                  <dt>用户总数</dt>
                  <dd>{{ formatCount(statValues.userCount) }}</dd>
                  <p class="index-note">人均 {{ derived.filesPerUser }} 个文件</p>
                </div>
                <div class="index-item">
                  <dt>分享总数</dt>
                  <dd>{{ formatCount(statValues.shareCount) }}</dd>
                  <p class="index-note">其中有效 {{ formatCount(statValues.activeShareCount) }} 个</p>
                </div>
                <div class="index-item">
                  <dt>下载总次数</dt>
                  <dd>{{ formatCount(statValues.downloadCountTotal) }}</dd>
                  <p class="index-note">平均每个分享 {{ derived.avgDownloads }} 次</p>
                </div>
                <div class="index-item">
                  <dt>操作日志数</dt>
                  <dd>{{ formatCount(statValues.logCount) }}</dd>
                  <p class="index-note">人均 {{ derived.logsPerUser }} 条</p>
                </div>
              </dl>
            </section>
          </el-tab-pane>

          <!-- 系统配置 -->
          <el-tab-pane label="系统配置" name="configs">
            <div class="filter-row">
              <el-button :icon="Refresh" @click="loadConfigs">刷新</el-button>
              <el-button
                type="primary"
                :loading="configsSaving"
                :disabled="!configDirty || configsSaving"
                @click="saveConfigs"
              >
                保存修改
              </el-button>
              <span v-if="configDirty" class="muted">有未保存修改</span>
              <span v-else class="muted">仅更新已存在的配置项，未知 key 会被忽略</span>
            </div>
            <AppErrorState v-if="configsError" :message="configsError" @retry="loadConfigs()" />
            <AppSkeleton v-else-if="configsLoading && !configs.length" :rows="6" />
            <AppTable v-else wide v-loading="configsLoading" :data="configs" size="small">
              <el-table-column prop="configKey" label="配置项" width="240" show-overflow-tooltip />
              <el-table-column label="配置值" min-width="220">
                <template #default="{ row }">
                  <el-input
                  v-model="row.configValue"
                  size="small"
                  :aria-label="'配置值：' + row.configKey"
                  @input="configDirty = true"
                />
                </template>
              </el-table-column>
              <el-table-column prop="remark" label="说明" min-width="180" show-overflow-tooltip />
              <el-table-column label="更新时间" width="170">
                <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
              </el-table-column>
              <template #empty>
                <el-empty description="暂无配置" :image-size="60" />
              </template>
            </AppTable>
          </el-tab-pane>
        </el-tabs>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Refresh } from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'
import {
  cancelAdminShare,
  getAdminStats,
  listAdminConfigs,
  listAdminLogs,
  listAdminShares,
  listAdminUsers,
  resetUserPassword,
  updateAdminConfigs,
  updateUserQuota,
  updateUserStatus
} from '../api/admin'
import { formatSize, formatTime } from '../utils/format'
import { AppErrorState, AppPageHeader, AppSkeleton, AppTable } from '../components/ui'

const router = useRouter()
const userStore = useUserStore()

const isAdmin = computed(() => userStore.userInfo?.role === 'ADMIN')
const activeTab = ref('users')

const moduleOptions = ['auth', 'user', 'file', 'folder', 'upload', 'recycle', 'share', 'admin']

// 用户
const users = ref([])
const usersLoading = ref(false)
const usersError = ref('')
const usersTotal = ref(0)
const usersPage = ref(1)
const usersSize = ref(10)
const userSearch = ref('')

// 分享
const shares = ref([])
const sharesLoading = ref(false)
const sharesError = ref('')
const sharesTotal = ref(0)
const sharesPage = ref(1)
const sharesSize = ref(10)
const shareKeyword = ref('')
const shareStatus = ref(null)

// 日志
const logs = ref([])
const logsLoading = ref(false)
const logsError = ref('')
const logsTotal = ref(0)
const logsPage = ref(1)
const logsSize = ref(10)
const logUserId = ref(null)
const logModule = ref('')
const logTimeRange = ref([])

// 统计
const stats = ref(null)
const statsLoading = ref(false)
const statsError = ref('')
const statsUpdatedAt = ref('')
const unitLevels = ['B', 'KB', 'MB', 'GB', 'TB']

const statValues = computed(() => {
  const data = stats.value || {}
  return {
    userCount: data.userCount,
    fileCount: data.fileCount,
    fileSizeTotal: data.fileSizeTotal,
    shareCount: data.shareCount,
    activeShareCount: data.activeShareCount,
    downloadCountTotal: data.downloadCountTotal,
    logCount: data.logCount
  }
})

function toNumber(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatCount(value) {
  if (value === null || value === undefined || value === '') return '—'
  const number = Number(value)
  return Number.isFinite(number) ? new Intl.NumberFormat('zh-CN').format(number) : String(value)
}

const derived = computed(() => {
  const values = statValues.value
  const shareCount = toNumber(values.shareCount)
  const activeShareCount = toNumber(values.activeShareCount)
  const fileCount = toNumber(values.fileCount)
  const userCount = toNumber(values.userCount)
  const byteTotal = toNumber(values.fileSizeTotal)
  const downloads = toNumber(values.downloadCountTotal)
  const logs = toNumber(values.logCount)
  const activeRate = shareCount > 0 ? Math.round((activeShareCount / shareCount) * 100) : 0
  return {
    activeRate,
    failedRate: shareCount > 0 ? 100 - activeRate : 0,
    failedShareCount: Math.max(shareCount - activeShareCount, 0),
    avgFileSize: fileCount > 0 ? formatSize(Math.round(byteTotal / fileCount)) : '—',
    avgDownloads: shareCount > 0 ? (downloads / shareCount).toFixed(1) : '—',
    filesPerUser: userCount > 0 ? (fileCount / userCount).toFixed(1) : '—',
    logsPerUser: userCount > 0 ? Math.round(logs / userCount) : '—',
    magnitude: byteTotal > 0 ? Math.min(unitLevels.length - 1, Math.floor(Math.log(byteTotal) / Math.log(1024))) : 0
  }
})

// 配置
const configs = ref([])
const configsLoading = ref(false)
const configsError = ref('')
const configsSaving = ref(false)
const configDirty = ref(false)

function permissionText(permission) {
  return { PREVIEW: '仅预览', DOWNLOAD: '可下载', UPLOAD: '可上传' }[permission] || permission || '-'
}

function shareStatusOf(row) {
  if (row.status === 0) return { text: '已取消', type: 'info' }
  if (row.status === 2) return { text: '已过期', type: 'warning' }
  if (row.expireTime) {
    const time = String(row.expireTime).replace(' ', 'T')
    if (new Date(time).getTime() < Date.now()) return { text: '已过期', type: 'warning' }
  }
  return { text: '有效', type: 'success' }
}

async function loadUsers(pageNo) {
  if (pageNo) usersPage.value = pageNo
  usersLoading.value = true
  usersError.value = ''
  try {
    const res = await listAdminUsers({
      search: userSearch.value.trim() || undefined,
      page: usersPage.value,
      size: usersSize.value
    })
    users.value = res.data?.records || []
    usersTotal.value = res.data?.total || 0
  } catch (error) {
    users.value = []
    usersTotal.value = 0
    usersError.value = error?.message || '用户列表加载失败'
  } finally {
    usersLoading.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  const action = next === 1 ? '启用' : '禁用'
  await ElMessageBox.confirm(
    action + '用户「' + row.username + '」？' + (next === 0 ? '禁用后该用户的旧 Token 立即失效。' : ''),
    action + '用户',
    { type: 'warning' }
  )
  await updateUserStatus(row.id, next)
  ElMessage.success('用户已' + action)
  await loadUsers()
}

async function adjustQuota(row) {
  const result = await ElMessageBox.prompt('请输入新的配额上限（字节，需不小于已用空间）', '调整配额', {
    inputValue: String(row.quotaBytes ?? 0),
    inputPattern: /^\d+$/,
    inputErrorMessage: '请输入非负整数（字节）'
  })
  const quotaBytes = Number(result.value)
  if (!Number.isSafeInteger(quotaBytes)) {
    ElMessage.warning('配额数值过大')
    return
  }
  await updateUserQuota(row.id, quotaBytes)
  ElMessage.success('配额已更新')
  await loadUsers()
}

async function resetPassword(row) {
  const result = await ElMessageBox.prompt('请输入新密码（6-20 位）', '重置密码', {
    inputValue: '',
    inputPattern: /^.{6,20}$/,
    inputErrorMessage: '密码长度需为 6-20 位'
  })
  await resetUserPassword(row.id, result.value)
  ElMessage.success('密码已重置，该用户旧 Token 立即失效')
}

async function loadShares(pageNo) {
  if (pageNo) sharesPage.value = pageNo
  sharesLoading.value = true
  sharesError.value = ''
  try {
    const res = await listAdminShares({
      keyword: shareKeyword.value.trim() || undefined,
      status: shareStatus.value === null || shareStatus.value === '' ? undefined : shareStatus.value,
      page: sharesPage.value,
      size: sharesSize.value
    })
    shares.value = res.data?.records || []
    sharesTotal.value = res.data?.total || 0
  } catch (error) {
    shares.value = []
    sharesTotal.value = 0
    sharesError.value = error?.message || '分享列表加载失败'
  } finally {
    sharesLoading.value = false
  }
}

async function cancelShareRow(row) {
  await ElMessageBox.confirm('强制取消分享「' + row.shareCode + '」？链接将立即失效。', '强制取消', {
    type: 'warning'
  })
  await cancelAdminShare(row.id)
  ElMessage.success('分享已取消')
  await loadShares()
}

async function loadLogs(pageNo) {
  if (pageNo) logsPage.value = pageNo
  logsLoading.value = true
  logsError.value = ''
  try {
    const range = logTimeRange.value || []
    const res = await listAdminLogs({
      userId: logUserId.value || undefined,
      module: logModule.value || undefined,
      startTime: range[0] || undefined,
      endTime: range[1] || undefined,
      page: logsPage.value,
      size: logsSize.value
    })
    logs.value = res.data?.records || []
    logsTotal.value = res.data?.total || 0
  } catch (error) {
    logs.value = []
    logsTotal.value = 0
    logsError.value = error?.message || '操作日志加载失败'
  } finally {
    logsLoading.value = false
  }
}

function resetLogFilter() {
  logUserId.value = null
  logModule.value = ''
  logTimeRange.value = []
  loadLogs(1)
}

async function loadStats() {
  statsLoading.value = true
  statsError.value = ''
  try {
    const res = await getAdminStats()
    stats.value = res.data || null
    statsUpdatedAt.value = new Date().toLocaleString('zh-CN', {
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hour12: false
    })
  } catch (error) {
    stats.value = null
    statsUpdatedAt.value = ''
    statsError.value = error?.message || '统计数据加载失败'
  } finally {
    statsLoading.value = false
  }
}

async function loadConfigs() {
  configsLoading.value = true
  configsError.value = ''
  try {
    const res = await listAdminConfigs()
    configs.value = res.data || []
    configDirty.value = false
  } catch (error) {
    configs.value = []
    configsError.value = error?.message || '系统配置加载失败'
  } finally {
    configsLoading.value = false
  }
}

async function saveConfigs() {
  configsSaving.value = true
  configsError.value = ''
  try {
    await updateAdminConfigs(
      configs.value.map((item) => ({ configKey: item.configKey, configValue: item.configValue }))
    )
    configDirty.value = false
    ElMessage.success('配置已保存')
    await loadConfigs()
  } catch (error) {
    configsError.value = error?.message || '配置保存失败'
  } finally {
    configsSaving.value = false
  }
}

function onTabChange(name) {
  if (name === 'users') loadUsers()
  if (name === 'shares') loadShares()
  if (name === 'logs') loadLogs()
  if (name === 'stats') loadStats()
  if (name === 'configs') loadConfigs()
}

function refreshAll() {
  if (!isAdmin.value) return
  onTabChange(activeTab.value)
}

onMounted(async () => {
  if (!userStore.userInfo) {
    try {
      await userStore.fetchMe()
    } catch {
      // 获取失败时保持非管理员视图
    }
  }
  if (isAdmin.value) {
    await loadUsers()
  }
})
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

.content {
  padding: 20px;
}

.filter-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.filter-row.wrap {
  flex-wrap: wrap;
}

.filter-input {
  width: 240px;
}

.load-alert {
  margin-bottom: 12px;
}

.status-select {
  width: 130px;
}

.id-input {
  width: 120px;
}

.time-range {
  width: 360px;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

/* 数据统计仪表盘：以大号容量数字为锚，刻度、分享占比与次级指标用细线分层。 */
.stats-dashboard {
  padding: var(--cd-space-2) 0 var(--cd-space-1);
}

.stats-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--cd-space-4);
  padding-bottom: var(--cd-space-3);
  border-bottom: 1px solid var(--cd-color-border);
}

.stats-head h2 {
  margin: 0;
  font-size: 17px;
  font-weight: 650;
  color: var(--cd-color-ink);
}

.stats-sub,
.stats-stamp {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--cd-color-ink-muted);
}

.stats-stamp {
  margin: 0;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.stats-body {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr);
  gap: var(--cd-space-6);
  padding: var(--cd-space-5) 0;
}

.storage-block,
.share-block {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.block-label {
  margin: 0;
  font-size: 13px;
  font-weight: 500;
  color: var(--cd-color-ink-soft);
}

.storage-value {
  margin: var(--cd-space-2) 0 0;
  font-family: var(--cd-font-mono);
  font-size: clamp(34px, 4.2vw, 52px);
  font-weight: 600;
  line-height: 1.04;
  letter-spacing: -0.035em;
  color: var(--cd-color-ink);
  font-variant-numeric: tabular-nums;
}

.ladder-row {
  display: flex;
  align-items: flex-end;
  gap: var(--cd-space-4);
  margin-top: var(--cd-space-3);
}

.ladder-caption {
  flex: none;
  font-size: 12px;
  color: var(--cd-color-ink-muted);
  white-space: nowrap;
}

.unit-ladder {
  display: flex;
  flex: 1;
  gap: 2px;
}

.unit-tick {
  flex: 1 1 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  font-family: var(--cd-font-mono);
  font-size: 12px;
  color: var(--cd-color-ink-soft);
}

.unit-tick::before {
  content: '';
  height: 4px;
  border-radius: 2px;
  background: var(--cd-color-border);
}

.unit-tick.is-active {
  color: var(--cd-color-primary);
  font-weight: 600;
}

.unit-tick.is-active::before {
  background: var(--cd-color-primary);
}

.block-note {
  margin: var(--cd-space-3) 0 0;
  font-size: 13px;
  color: var(--cd-color-ink-muted);
}

.storage-block .block-note,
.share-block .block-note {
  margin-top: auto;
  padding-top: var(--cd-space-3);
}

.block-note strong {
  color: var(--cd-color-ink);
  font-weight: 600;
}

.share-block {
  padding-left: var(--cd-space-6);
  border-left: 1px solid var(--cd-color-border);
}

.block-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--cd-space-3);
}

.block-figure {
  font-family: var(--cd-font-mono);
  font-size: 13px;
  color: var(--cd-color-ink-muted);
  font-variant-numeric: tabular-nums;
}

.split-bar {
  height: 10px;
  margin-top: var(--cd-space-3);
  overflow: hidden;
  border-radius: 999px;
  background: var(--cd-color-surface-muted);
}

.split-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: var(--cd-color-primary);
  transition: width var(--cd-duration-base) var(--cd-ease);
}

.split-legend {
  display: grid;
  grid-template-columns: 1fr;
  gap: var(--cd-space-2);
  margin: var(--cd-space-3) 0 0;
  padding: 0;
  list-style: none;
  font-size: 13px;
  color: var(--cd-color-ink-soft);
}

.split-legend li {
  display: flex;
  align-items: center;
  gap: 8px;
}

.split-value {
  margin-left: auto;
  font-family: var(--cd-font-mono);
  color: var(--cd-color-ink);
  font-variant-numeric: tabular-nums;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--cd-color-border);
}

.dot-active {
  background: var(--cd-color-primary);
}

.stats-index {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  margin: 0;
  border-top: 1px solid var(--cd-color-border);
}

.index-item {
  min-width: 0;
  padding: var(--cd-space-4) var(--cd-space-4) 0 0;
  border-right: 1px solid var(--cd-color-border);
}

.index-item:not(:first-child) {
  padding-left: var(--cd-space-4);
}

.index-item:last-child {
  border-right: none;
}

.index-item dt {
  font-size: 13px;
  color: var(--cd-color-ink-soft);
}

.index-item dd {
  margin: var(--cd-space-2) 0 0;
  font-family: var(--cd-font-mono);
  font-size: 26px;
  font-weight: 600;
  line-height: 1.1;
  color: var(--cd-color-ink);
  font-variant-numeric: tabular-nums;
}

.index-note {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--cd-color-ink-muted);
}

/* F1/F5: token-driven page shell, data hierarchy and mobile filters. */
.page {
  min-height: 100dvh;
  background: var(--cd-color-bg);
}

.content {
  width: min(var(--cd-content-max), 100%);
  margin: 0 auto;
  padding: var(--cd-space-5);
}

@media (max-width: 1100px) {
  .stats-body {
    grid-template-columns: 1fr;
    gap: var(--cd-space-5);
  }

  .share-block {
    padding-top: var(--cd-space-5);
    padding-left: 0;
    border-top: 1px solid var(--cd-color-border);
    border-left: none;
  }

  .stats-index {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .index-item:nth-child(2) {
    border-right: none;
  }

  .index-item:nth-child(3),
  .index-item:nth-child(4) {
    padding-top: var(--cd-space-4);
    border-top: 1px solid var(--cd-color-border);
  }
}

@media (max-width: 768px) {
  .content {
    padding: var(--cd-space-3);
  }

  .filter-row {
    align-items: stretch;
    flex-wrap: wrap;
  }

  .filter-input,
  .status-select,
  .id-input,
  .time-range {
    width: 100%;
  }

  .stats-head {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--cd-space-2);
  }

  .stats-stamp {
    white-space: normal;
  }

  .pager :deep(.el-pagination__sizes) {
    display: none;
  }
}

@media (max-width: 600px) {
  .stats-index {
    grid-template-columns: 1fr;
  }

  .index-item {
    padding: var(--cd-space-4) 0 0;
    border-right: none;
    border-top: 1px solid var(--cd-color-border);
  }

  .index-item:first-child {
    padding-top: 0;
    border-top: none;
  }

  .index-item:not(:first-child) {
    padding-left: 0;
  }
}
</style>
