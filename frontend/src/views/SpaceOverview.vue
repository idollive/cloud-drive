<template>
  <main class="space-page">
    <AppPageHeader title="空间概览" subtitle="已用容量不含回收站与旧版本；长期未打开以修改时间近似">
      <template #back>
        <el-button :icon="ArrowLeft" circle aria-label="返回我的文件" @click="router.push('/')" />
      </template>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
    </AppPageHeader>

    <AppErrorState v-if="error" :message="error" @retry="load" />
    <div v-else-if="loading && !overview" class="space-skeleton">
      <ChartSkeleton variant="chart" :height="220" />
      <ChartSkeleton variant="chart" :height="220" />
    </div>
    <div v-else-if="overview" v-loading="loading" class="space-body">
      <p class="sr-only" role="status" aria-live="polite">空间数据已更新</p>
      <section class="hero">
        <RingChart
          :value="overview.usedBytes"
          :max="overview.quotaBytes"
          :used-text="formatSize(overview.usedBytes)"
          :total-text="overview.quotaBytes > 0 ? formatSize(overview.quotaBytes) : '不限'"
          :unlimited="overview.quotaBytes <= 0"
          caption="已用 / 共"
          aria-label="我的空间使用率"
        />
        <div class="hero-copy">
          <p class="hero-kicker">
            <span class="hero-icon cd-icon-enter" :style="{ '--cd-icon-delay': '0ms' }" aria-hidden="true">
              <el-icon><DataLine /></el-icon>
            </span>
            我的空间
          </p>
          <h2 class="hero-value">
            <AnimatedNumber :value="overview.usedBytes" :formatter="formatSize" />
            <span>/ {{ overview.quotaBytes > 0 ? formatSize(overview.quotaBytes) : '不限' }}</span>
          </h2>
          <p class="hero-note">
            回收站 {{ formatCount(overview.recycleCount) }} 个 · {{ formatSize(overview.recycleBytes) }}；
            保留期 {{ overview.retentionDays }} 天
          </p>
          <el-progress
            v-if="overview.quotaBytes > 0"
            :percentage="usagePercent"
            :stroke-width="8"
            :show-text="false"
            aria-label="空间使用率"
          />
          <p v-if="usagePercent >= 80" class="hero-alert" role="status">
            空间已用 {{ usagePercent }}%，建议先清理很久没打开的大文件。
          </p>
          <div class="hero-actions">
            <el-button type="primary" @click="router.push('/')">上传文件</el-button>
            <el-button @click="router.push('/shares')">我的分享</el-button>
          </div>
        </div>
      </section>

      <section class="panel">
        <header class="panel-head">
          <h3>
            <span class="panel-icon cd-icon-enter" :style="{ '--cd-icon-delay': '60ms' }" aria-hidden="true">
              <el-icon><Coin /></el-icon>
            </span>
            可释放空间
          </h3>
          <p>建议按文件大小与最近修改时间计算</p>
        </header>
        <div v-if="recommendations.length" class="advice-grid">
          <article v-for="item in recommendations" :key="item.type" class="advice-card">
            <h4>{{ item.title }}</h4>
            <p class="advice-detail">{{ item.detail }}</p>
            <p class="advice-number">
              {{ formatCount(item.count) }} 个 · 约 {{ formatSize(item.releaseBytes) }}
            </p>
            <p class="advice-hint">{{ item.hint }}</p>
            <el-button text type="primary" @click="goAdvice(item)">去处理</el-button>
          </article>
        </div>
        <p v-else class="chart-empty">空间很干净，没有可释放的大文件</p>
      </section>

      <div class="panel-grid">
        <section class="panel">
          <header class="panel-head">
            <h3>
            <span class="panel-icon cd-icon-enter" :style="{ '--cd-icon-delay': '120ms' }" aria-hidden="true">
              <el-icon><PieChart /></el-icon>
            </span>
            文件类型
          </h3>
            <p>按容量，不含回收站</p>
          </header>
          <BarChart
            :items="typeItems"
            stacked
            :value-formatter="formatSize"
            aria-label="我的文件类型构成"
            empty-text="你还没有文件，立即上传"
            @item-click="(item) => openFileDrilldown(item.label + ' · 文件明细', { category: item.label })"
          />
        </section>
        <section class="panel">
          <header class="panel-head">
            <h3>
            <span class="panel-icon cd-icon-enter" :style="{ '--cd-icon-delay': '180ms' }" aria-hidden="true">
              <el-icon><Upload /></el-icon>
            </span>
            本周上传
          </h3>
            <p>每天成功上传的容量</p>
          </header>
          <BarChart
            :items="uploadItems"
            orientation="vertical"
            :value-formatter="formatSize"
            aria-label="近 7 天上传容量"
            empty-text="这周还没有上传"
            @item-click="(item) => openFileDrilldown(item.label + ' · 上传文件', { startTime: item.date + ' 00:00:00', endTime: item.date + ' 23:59:59' })"
          />
        </section>
      </div>

      <div class="panel-grid">
        <section class="panel">
          <header class="panel-head">
            <h3>
            <span class="panel-icon cd-icon-enter" :style="{ '--cd-icon-delay': '240ms' }" aria-hidden="true">
              <el-icon><Share /></el-icon>
            </span>
            分享使用
          </h3>
            <p>近 7 天查看与下载</p>
          </header>
          <LineChart
            :series="shareSeries"
            :labels="shareLabels"
            :value-formatter="formatCount"
            aria-label="我的分享使用趋势"
          />
        </section>
        <section class="panel">
          <header class="panel-head">
            <h3>
            <span class="panel-icon cd-icon-enter" :style="{ '--cd-icon-delay': '300ms' }" aria-hidden="true">
              <el-icon><Link /></el-icon>
            </span>
            我的分享
          </h3>
            <p>有效 / 3 天内到期 / 已过期 / 已取消 / 次数用尽</p>
          </header>
          <BarChart
            :items="shareStatusItems"
            stacked
            :value-formatter="formatCount"
            aria-label="我的分享状态构成"
            empty-text="还没有分享"
            @item-click="(item) => openShareDrilldown(item.label + ' · 分享明细', item.key)"
          />
        </section>
      </div>

      <div class="panel-grid">
        <section class="panel">
          <header class="panel-head">
            <h3>
            <span class="panel-icon cd-icon-enter" :style="{ '--cd-icon-delay': '360ms' }" aria-hidden="true">
              <el-icon><Clock /></el-icon>
            </span>
            最近动态
          </h3>
            <p>最近 20 条上传、删除、重命名与分享</p>
          </header>
          <ol v-if="activities.length" class="timeline">
            <li v-for="item in activities" :key="item.id" class="timeline-item">
              <span class="timeline-dot" aria-hidden="true"></span>
              <div class="timeline-body">
                <p class="timeline-title">{{ activityTitle(item) }}</p>
                <p v-if="item.detail" class="timeline-detail">{{ item.detail }}</p>
                <time class="timeline-time">{{ item.time }}</time>
              </div>
            </li>
          </ol>
          <p v-else class="chart-empty">还没有操作记录</p>
        </section>

        <section class="panel">
          <header class="panel-head">
            <h3>
            <span class="panel-icon cd-icon-enter" :style="{ '--cd-icon-delay': '420ms' }" aria-hidden="true">
              <el-icon><Tickets /></el-icon>
            </span>
            传输状态
          </h3>
            <p>进行中与最近失败</p>
          </header>
          <div v-if="activeUploads.length" class="upload-list">
            <article v-for="item in activeUploads" :key="item.uploadId" class="upload-item">
              <div class="upload-head">
                <span class="upload-name">{{ item.fileName }}</span>
                <span class="upload-size">{{ formatSize(item.fileSize) }}</span>
              </div>
              <el-progress :percentage="item.progress" :stroke-width="6" />
              <p class="upload-note">有效期至 {{ item.expireTime }}</p>
            </article>
          </div>
          <p v-else class="muted-line">没有进行中的上传</p>

          <div v-if="failedUploads.length" class="upload-failed">
            <p class="upload-sub">最近失败</p>
            <article v-for="item in failedUploads" :key="item.uploadId" class="upload-item is-failed">
              <span class="upload-name">{{ item.fileName }}</span>
              <span class="upload-size">{{ formatSize(item.fileSize) }} · 已过期</span>
            </article>
          </div>
        </section>
      </div>
    </div>

    <ChartDrilldownDrawer
      v-model="drill.visible"
      :title="drill.title"
      :kind="drill.kind"
      :rows="drill.rows"
      :loading="drill.loading"
      :error="drill.error"
      :show-owner="false"
      @retry="loadDrill"
    />
  </main>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowLeft, Clock, Coin, DataLine, Link, PieChart, Refresh, Share, Tickets, Upload } from '@element-plus/icons-vue'
import { getMyOverview } from '../api/overview'
import { searchFiles } from '../api/search'
import { listShares } from '../api/share'
import { formatSize } from '../utils/format'
import { AppErrorState, AppPageHeader } from '../components/ui'
import { AnimatedNumber, BarChart, ChartDrilldownDrawer, ChartSkeleton, LineChart, RingChart } from '../components/charts'
import { STATUS_COLORS, TEAL_RAMP } from '../components/charts/palette'

const router = useRouter()
const overview = ref(null)
const loading = ref(false)
const error = ref('')

const usagePercent = computed(() => {
  if (!overview.value || overview.value.quotaBytes <= 0) return 0
  return Math.min(100, Math.round((overview.value.usedBytes / overview.value.quotaBytes) * 100))
})

const typeItems = computed(() =>
  (overview.value?.typeDistribution || []).map((slice, index) => ({
    label: slice.label,
    value: slice.sizeBytes,
    ratio: slice.ratio,
    color: TEAL_RAMP[index] || 'var(--cd-color-ink-muted)',
    detail: `${formatCount(slice.count)} 个文件`
  }))
)

const uploadItems = computed(() =>
  (overview.value?.uploadTrend || []).map((point) => ({
    label: point.date,
    value: point.sizeBytes,
    color: TEAL_RAMP[0],
    date: point.date,
    detail: `${formatCount(point.count)} 个`
  }))
)

const shareLabels = computed(() => (overview.value?.shareTrend || []).map((point) => point.date))
const shareSeries = computed(() => [
  { name: '查看', values: (overview.value?.shareTrend || []).map((point) => point.views) },
  { name: '下载', values: (overview.value?.shareTrend || []).map((point) => point.downloads) }
])

const shareStatusItems = computed(() =>
  (overview.value?.shareStatus || []).map((slice) => ({
    key: slice.key,
    label: slice.label,
    value: slice.count,
    ratio: slice.ratio,
    color: STATUS_COLORS[slice.key] || TEAL_RAMP[0]
  }))
)

const activities = computed(() => overview.value?.activities || [])
const recommendations = computed(() => overview.value?.recommendations || [])
const activeUploads = computed(() => overview.value?.activeUploads || [])
const failedUploads = computed(() => overview.value?.failedUploads || [])

/* === 图表下钻 === */
const drill = reactive({
  visible: false,
  title: '',
  kind: 'file',
  rows: [],
  loading: false,
  error: '',
  last: null
})

function parseTime(value) {
  if (!value) return 0
  return new Date(String(value).replace(' ', 'T')).getTime()
}

function matchesShareState(row, key) {
  const now = Date.now()
  const expireAt = parseTime(row.expireTime)
  const expired = row.status === 2 || (expireAt > 0 && expireAt < now)
  const cancelled = row.status === 0
  const exhausted =
    Number(row.maxDownloads) > 0 && Number(row.downloadCount) >= Number(row.maxDownloads)
  if (key === 'active') return row.status === 1 && !expired && !exhausted
  if (key === 'expiring') {
    return row.status === 1 && !expired && expireAt > 0 && expireAt - now <= 3 * 86400000
  }
  if (key === 'expired') return expired
  if (key === 'cancelled') return cancelled
  if (key === 'exhausted') return exhausted
  return true
}

function openFileDrilldown(title, params) {
  drill.visible = true
  drill.title = title
  drill.kind = 'file'
  drill.rows = []
  drill.error = ''
  drill.last = { kind: 'file', params }
  loadDrill()
}

function openShareDrilldown(title, key) {
  drill.visible = true
  drill.title = title
  drill.kind = 'share'
  drill.rows = []
  drill.error = ''
  drill.last = { kind: 'share', key }
  loadDrill()
}

async function loadDrill() {
  if (!drill.last) return
  drill.loading = true
  drill.error = ''
  try {
    if (drill.last.kind === 'file') {
      const res = await searchFiles({ ...drill.last.params, page: 1, size: 50 })
      drill.rows = res.data?.records || []
    } else {
      const res = await listShares({ page: 1, size: 100 })
      drill.rows = (res.data?.records || []).filter((row) =>
        matchesShareState(row, drill.last.key)
      )
    }
  } catch (err) {
    drill.error = err?.message || '明细加载失败，请稍后重试'
  } finally {
    drill.loading = false
  }
}

const ACTIVITY_TITLES = {
  'file:upload': '上传文件',
  'file:delete': '删除文件',
  'file:rename': '重命名文件',
  'file:move': '移动文件',
  'file:copy': '复制文件',
  'folder:create': '新建文件夹',
  'folder:delete': '删除文件夹',
  'share:create': '创建分享',
  'share:cancel': '取消分享',
  'upload:merge': '完成上传',
  'recycle:restore': '恢复文件',
  'recycle:purge': '彻底删除文件'
}

function activityTitle(item) {
  return ACTIVITY_TITLES[`${item.module}:${item.action}`] || `${item.module} · ${item.action}`
}

function goAdvice(item) {
  if (item.type === 'recycle') {
    router.push({ path: '/', query: { recycle: '1' } })
    return
  }
  router.push('/')
}

function formatCount(value) {
  const number = Number(value)
  return Number.isFinite(number) ? new Intl.NumberFormat('zh-CN').format(number) : '—'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await getMyOverview()
    overview.value = res.data || null
  } catch (err) {
    error.value = err?.message || '空间概览加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.space-page {
  width: min(var(--cd-content-max), 100%);
  min-height: 100dvh;
  margin: 0 auto;
  padding: var(--cd-space-5);
  background: var(--cd-color-bg);
}

.space-body {
  display: flex;
  flex-direction: column;
  gap: var(--cd-space-5);
  margin-top: var(--cd-space-4);
}

.space-skeleton {
  display: grid;
  gap: var(--cd-space-4);
  margin-top: var(--cd-space-4);
}

.hero {
  display: flex;
  align-items: center;
  gap: var(--cd-space-6);
  padding: var(--cd-space-5);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-lg);
}

.hero-copy {
  flex: 1;
  min-width: 0;
}

.hero-kicker {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
  letter-spacing: 0.08em;
}

.hero-icon {
  display: inline-grid;
  place-items: center;
  width: 22px;
  height: 22px;
  color: var(--cd-color-primary);
  font-size: 14px;
  background: var(--cd-color-primary-soft);
  border-radius: var(--cd-radius-sm);
}

.hero-value {
  margin: 4px 0 0;
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: clamp(28px, 3.6vw, 42px);
  font-weight: 650;
  line-height: 1.1;
}

.hero-value span {
  color: var(--cd-color-ink-muted);
  font-size: 0.5em;
  font-weight: 400;
}

.hero-note {
  margin: var(--cd-space-2) 0;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.hero-alert {
  margin: var(--cd-space-2) 0;
  padding: 8px 12px;
  color: var(--cd-color-warning);
  font-size: 13px;
  background: var(--cd-color-warning-soft);
  border-radius: var(--cd-radius-sm);
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--cd-space-2);
  margin-top: var(--cd-space-3);
}

.panel {
  min-width: 0;
  padding: var(--cd-space-4);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
}

.panel-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--cd-space-4);
}

.panel-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--cd-space-2);
  margin-bottom: var(--cd-space-3);
}

.panel-head h3 {
  display: flex;
  align-items: center;
  gap: var(--cd-space-2);
  margin: 0;
  color: var(--cd-color-ink);
  font-size: 14px;
  font-weight: 600;
}

.panel-icon {
  display: inline-grid;
  place-items: center;
  width: 20px;
  height: 20px;
  color: var(--cd-color-primary);
  font-size: 13px;
  background: var(--cd-color-primary-soft);
  border-radius: var(--cd-radius-sm);
}

.panel-head p {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 11px;
  text-align: right;
}

.advice-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: var(--cd-space-3);
}

.advice-card {
  padding: var(--cd-space-4);
  background: var(--cd-color-surface-muted);
  border-radius: var(--cd-radius-md);
}

.advice-card h4 {
  margin: 0;
  color: var(--cd-color-ink);
  font-size: 14px;
}

.advice-detail,
.advice-hint {
  margin: 4px 0 0;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.advice-number {
  margin: var(--cd-space-2) 0 0;
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 15px;
}

.timeline {
  display: grid;
  gap: var(--cd-space-3);
  margin: 0;
  padding: 0;
  list-style: none;
}

.timeline-item {
  display: flex;
  gap: var(--cd-space-3);
}

.timeline-dot {
  width: 8px;
  height: 8px;
  flex: 0 0 8px;
  margin-top: 6px;
  background: var(--cd-color-primary);
  border-radius: 50%;
}

.timeline-body {
  min-width: 0;
}

.timeline-title {
  margin: 0;
  color: var(--cd-color-ink-soft);
  font-size: 13px;
}

.timeline-detail {
  margin: 2px 0 0;
  overflow: hidden;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.timeline-time {
  color: var(--cd-color-ink-muted);
  font-family: var(--cd-font-mono);
  font-size: 11px;
}

.upload-list,
.upload-failed {
  display: grid;
  gap: var(--cd-space-3);
}

.upload-failed {
  margin-top: var(--cd-space-4);
  padding-top: var(--cd-space-3);
  border-top: 1px solid var(--cd-color-border);
}

.upload-item {
  display: grid;
  gap: 4px;
}

.upload-head,
.upload-item.is-failed {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--cd-space-2);
}

.upload-name {
  overflow: hidden;
  color: var(--cd-color-ink-soft);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.upload-size,
.upload-note,
.upload-sub {
  color: var(--cd-color-ink-muted);
  font-size: 11px;
}

.upload-note,
.upload-sub {
  margin: 0;
}

.upload-sub {
  margin-bottom: var(--cd-space-2);
  font-weight: 600;
}

.muted-line {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 13px;
}

.chart-empty {
  margin: 0;
  padding: var(--cd-space-5) 0;
  color: var(--cd-color-ink-muted);
  font-size: 13px;
  text-align: center;
  background: var(--cd-color-surface-muted);
  border-radius: var(--cd-radius-md);
}

@media (max-width: 1100px) {
  .panel-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 768px) {
  .space-page {
    padding: var(--cd-space-3);
  }

  .hero {
    flex-direction: column;
    align-items: stretch;
    text-align: center;
  }

  .hero-actions {
    justify-content: center;
  }

  .panel-head {
    flex-direction: column;
    align-items: flex-start;
  }

  .panel-head p {
    text-align: left;
  }
}
</style>