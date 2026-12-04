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
            <div v-else-if="statsLoading && !stats" class="stats-skeleton">
              <ChartSkeleton variant="chart" :height="220" />
              <ChartSkeleton variant="chart" :height="220" />
            </div>
            <section v-else v-loading="statsLoading" class="stats-dashboard" aria-labelledby="stats-heading">
              <header class="stats-head">
                <div>
                  <h2 id="stats-heading">全站数据概览</h2>
                  <p class="stats-sub">容量、分享与使用情况；已用容量不含回收站与历史版本</p>
                </div>
                <div class="stats-head-actions">
                  <p v-if="statsUpdatedAt" class="stats-stamp" role="status" aria-live="polite">更新于 {{ statsUpdatedAt }}</p>
                  <el-button :icon="Refresh" @click="loadStats">刷新</el-button>
                </div>
              </header>

              <div class="kpi-bento">
                <article class="bento-hero">
                  <span class="bento-hero__icon cd-icon-enter" :style="{ '--cd-icon-delay': '0ms' }" aria-hidden="true">
                    <el-icon><Coin /></el-icon>
                  </span>
                  <p class="bento-hero__label">逻辑占用</p>
                  <p class="bento-hero__value">
                    <AnimatedNumber :value="Number(kpi.fileSizeTotal) || 0" :formatter="formatSize" />
                  </p>
                  <p class="bento-hero__meta">
                    文件 {{ formatCount(kpi.fileCount) }} · 目录 {{ formatCount(kpi.folderCount) }}
                  </p>
                  <div class="bento-hero__foot">
                    <span>平均每个文件</span>
                    <strong>{{ avgFileSizeText }}</strong>
                  </div>
                  <p class="bento-hero__note">不含回收站与历史版本</p>
                </article>

                <StatCard
                  label="用户总数"
                  :value="formatCount(kpi.userCount)"
                  :numeric-value="Number(kpi.userCount) || 0"
                  :value-formatter="formatCount"
                  :hint="`禁用 ${formatCount(kpi.disabledUserCount)} 个`"
                  tone="primary"
                  :icon-delay="60"
                >
                  <template #icon><el-icon><User /></el-icon></template>
                </StatCard>
                <StatCard
                  label="有效分享"
                  :value="formatCount(kpi.activeShareCount)"
                  :numeric-value="Number(kpi.activeShareCount) || 0"
                  :value-formatter="formatCount"
                  :hint="`共 ${formatCount(kpi.shareCount)} 个`"
                  :icon-delay="120"
                >
                  <template #icon><el-icon><Share /></el-icon></template>
                </StatCard>
                <StatCard
                  label="累计下载"
                  :value="formatCount(kpi.downloadCountTotal)"
                  :numeric-value="Number(kpi.downloadCountTotal) || 0"
                  :value-formatter="formatCount"
                  hint="仅分享下载"
                  tone="warning"
                  :icon-delay="180"
                >
                  <template #icon><el-icon><Download /></el-icon></template>
                </StatCard>
                <StatCard
                  label="今日上传"
                  :value="formatSize(kpi.todayUploadSize)"
                  :numeric-value="Number(kpi.todayUploadSize) || 0"
                  :value-formatter="formatSize"
                  :hint="`${formatCount(kpi.todayUploadCount)} 个文件`"
                  :icon-delay="240"
                >
                  <template #icon><el-icon><Upload /></el-icon></template>
                </StatCard>
                <StatCard
                  label="回收站"
                  :value="formatCount(recycle.count)"
                  :numeric-value="Number(recycle.count) || 0"
                  :value-formatter="formatCount"
                  :hint="`占用 ${formatSize(recycle.sizeBytes)} · 保留 ${recycle.retentionDays || 0} 天`"
                  tone="danger"
                  :icon-delay="300"
                >
                  <template #icon><el-icon><Delete /></el-icon></template>
                </StatCard>
              </div>

              <div class="chart-bento">
                <section class="chart-card is-wide">
                  <header class="chart-head">
                    <h3>近 30 天上传</h3>
                    <p>按合并完成时间归属</p>
                  </header>
                  <LineChart
                    :series="uploadSeries"
                    :labels="uploadLabels"
                    :value-formatter="formatSize"
                    interactive
                    aria-label="近 30 天上传容量趋势"
                    @point-click="(point) => openFileDrilldown(point.label + ' · 上传文件', { startTime: point.label + ' 00:00:00', endTime: point.label + ' 23:59:59' })"
                  />
                </section>
                <section class="chart-card">
                  <header class="chart-head">
                    <h3>近 30 天下载</h3>
                    <p>分享下载成功次数</p>
                  </header>
                  <LineChart
                    :series="downloadSeries"
                    :labels="downloadLabels"
                    :value-formatter="formatCount"
                    aria-label="近 30 天分享下载趋势"
                  />
                </section>
              </div>

              <div class="chart-bento">
                <section class="chart-card is-wide">
                  <header class="chart-head">
                    <h3>文件类型占用</h3>
                    <p>按逻辑容量，与总量同口径</p>
                  </header>
                  <BarChart
                    :items="typeItems"
                    stacked
                    :value-formatter="formatSize"
                    aria-label="文件类型占用构成"
                    empty-text="暂无可分类的文件"
                    @item-click="(item) => openFileDrilldown(item.label + ' · 文件明细', { category: item.label })"
                  />
                </section>
                <section class="chart-card">
                  <header class="chart-head">
                    <h3>大小分布</h3>
                    <p>5 档，左闭右开</p>
                  </header>
                  <BarChart
                    :items="sizeItems"
                    orientation="vertical"
                    :value-formatter="formatCount"
                    aria-label="文件大小分布"
                    empty-text="暂无可统计的文件"
                    @item-click="(item) => openFileDrilldown(item.label + ' · 文件明细', { sizeMin: item.range[0], sizeMax: item.range[1] ?? undefined })"
                  />
                </section>
              </div>

              <div class="chart-bento">
                <section class="chart-card is-wide">
                  <header class="chart-head">
                    <h3>目录占用 TOP10</h3>
                    <p>按目录子树聚合，根目录单列</p>
                  </header>
                  <BarChart
                    :items="folderItems"
                    :value-formatter="formatSize"
                    aria-label="目录占用排行"
                    empty-text="暂无可统计的目录"
                    @item-click="(item) => openFileDrilldown(item.label + ' · 文件明细', { folderId: item.id })"
                  />
                </section>
                <section class="chart-card">
                  <header class="chart-head">
                    <h3>大文件 TOP10</h3>
                    <p>按单文件占用降序</p>
                  </header>
                  <BarChart
                    :items="fileItems"
                    :value-formatter="formatSize"
                    aria-label="大文件排行"
                    empty-text="暂无文件"
                    @item-click="(item) => openFileDrilldown(item.label, { keyword: item.label })"
                  />
                </section>
              </div>

              <div class="chart-bento">
                <section class="chart-card">
                  <header class="chart-head">
                    <h3>分享状态</h3>
                    <p>有效 / 3 天内到期 / 已过期 / 已取消 / 次数用尽</p>
                  </header>
                  <BarChart
                    :items="shareStatusItems"
                    stacked
                    :value-formatter="formatCount"
                    aria-label="分享状态构成"
                    empty-text="暂无分享"
                    @item-click="(item) => openShareDrilldown(item.label + ' · 分享明细', { status: SHARE_STATUS_FILTER[item.key] })"
                  />
                </section>
                <section class="chart-card is-wide">
                  <header class="chart-head">
                    <h3>近 7 天下载 TOP10 分享</h3>
                    <p>同一访客多次计</p>
                  </header>
                  <BarChart
                    :items="topShareItems"
                    :value-formatter="formatCount"
                    aria-label="分享下载排行"
                    empty-text="近 7 天没有下载"
                    @item-click="(item) => openShareDrilldown(item.label + ' · 分享明细', { keyword: item.label })"
                  />
                </section>
              </div>

              <section class="chart-card">
                <header class="chart-head">
                  <h3>账号用量</h3>
                  <p>已用不含回收站；配额为 0 表示不限</p>
                </header>
                <div class="stats-table-wrap">
                  <table class="stats-table">
                    <thead>
                      <tr>
                        <th scope="col">账号</th>
                        <th scope="col">已用</th>
                        <th scope="col">回收站</th>
                        <th scope="col">配额</th>
                        <th scope="col">占比</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr v-for="row in userUsage" :key="row.userId">
                        <th scope="row">{{ row.username }}</th>
                        <td>{{ formatSize(row.usedBytes) }}</td>
                        <td>{{ formatSize(row.recycleBytes) }}</td>
                        <td>{{ row.quotaBytes > 0 ? formatSize(row.quotaBytes) : '不限' }}</td>
                        <td class="usage-cell">
                          <el-progress
                            :percentage="Math.min(100, row.ratio)"
                            :stroke-width="6"
                            :show-text="false"
                          />
                          <span>{{ row.quotaBytes > 0 ? row.ratio + '%' : '—' }}</span>
                        </td>
                      </tr>
                      <tr v-if="!userUsage.length">
                        <td colspan="5" class="table-empty">暂无账号</td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </section>

              <div class="chart-bento">
                <section class="chart-card is-wide">
                  <header class="chart-head">
                    <h3>疑似批量抓取</h3>
                    <p>同一 IP 对同一分享 10 分钟内下载成功 ≥3 次，或提取码错误 ≥5 次；IP 已脱敏</p>
                  </header>
                  <div v-if="anomalies.length" class="stats-table-wrap">
                    <table class="stats-table">
                      <thead>
                        <tr>
                          <th scope="col">IP</th>
                          <th scope="col">分享码</th>
                          <th scope="col">命中</th>
                          <th scope="col">最近</th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr v-for="(row, index) in anomalies" :key="index">
                          <th scope="row">{{ row.ip }}</th>
                          <td>{{ row.shareCode }}</td>
                          <td>{{ row.reason === 'download' ? `下载 ${row.hits} 次` : `提取码错误 ${row.hits} 次` }}</td>
                          <td>{{ row.lastTime }}</td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                  <p v-else class="chart-empty">近 7 天没有发现异常下载</p>
                </section>
                <section class="chart-card">
                  <header class="chart-head">
                    <h3>回收站</h3>
                    <p>保留期 {{ recycle.retentionDays || 0 }} 天</p>
                  </header>
                  <div class="recycle-figures">
                    <div>
                      <span class="recycle-label">数量</span>
                      <strong>{{ formatCount(recycle.count) }}</strong>
                    </div>
                    <div>
                      <span class="recycle-label">占用</span>
                      <strong>{{ formatSize(recycle.sizeBytes) }}</strong>
                    </div>
                  </div>
                </section>
              </div>
            </section>

            <ChartDrilldownDrawer
              v-model="drill.visible"
              :title="drill.title"
              :kind="drill.kind"
              :rows="drill.rows"
              :loading="drill.loading"
              :error="drill.error"
              :limit="50"
              @retry="loadDrill"
            />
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
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Coin, Delete, Download, Refresh, Share, Upload, User } from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'
import {
  cancelAdminShare,
  getAdminDashboard,
  listAdminConfigs,
  listAdminLogs,
  listAdminShares,
  listAdminUsers,
  resetUserPassword,
  searchAdminFiles,
  updateAdminConfigs,
  updateUserQuota,
  updateUserStatus
} from '../api/admin'
import { formatSize, formatTime } from '../utils/format'
import { AppErrorState, AppPageHeader, AppSkeleton, AppTable } from '../components/ui'
import { AnimatedNumber, BarChart, ChartDrilldownDrawer, ChartSkeleton, LineChart, StatCard } from '../components/charts'
import { STATUS_COLORS, TEAL_RAMP } from '../components/charts/palette'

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
const kpi = computed(() => stats.value?.kpi || {})
const avgFileSizeText = computed(() => {
  const count = Number(kpi.value.fileCount) || 0
  if (!count) return '—'
  return formatSize(Math.round((Number(kpi.value.fileSizeTotal) || 0) / count))
})
const uploadLabels = computed(() => (stats.value?.uploadTrend || []).map((point) => point.date))
const uploadSeries = computed(() => [
  { name: '上传容量', values: (stats.value?.uploadTrend || []).map((point) => point.sizeBytes) }
])
const downloadLabels = computed(() => (stats.value?.downloadTrend || []).map((point) => point.date))
const downloadSeries = computed(() => [
  { name: '下载次数', values: (stats.value?.downloadTrend || []).map((point) => point.count) }
])
const typeItems = computed(() =>
  (stats.value?.typeDistribution || []).map((slice, index) => ({
    label: slice.label,
    value: slice.sizeBytes,
    ratio: slice.ratio,
    color: TEAL_RAMP[index] || 'var(--cd-color-ink-muted)',
    detail: `${formatCount(slice.count)} 个文件`
  }))
)
const SIZE_LABELS = ['<1MB', '1–10MB', '10–100MB', '100MB–1GB', '>1GB']
const SIZE_RANGES = [
  [0, 1048575],
  [1048576, 10485759],
  [10485760, 104857599],
  [104857600, 1073741823],
  [1073741824, null]
]
const sizeItems = computed(() =>
  (stats.value?.sizeDistribution || []).map((bucket, index) => ({
    label: SIZE_LABELS[index] || bucket.label,
    value: bucket.count,
    color: index === 4 ? 'var(--cd-color-warning)' : TEAL_RAMP[0],
    range: SIZE_RANGES[index] || [null, null],
    detail: formatSize(bucket.sizeBytes)
  }))
)
const folderItems = computed(() =>
  (stats.value?.topFolders || []).map((item, index) => ({
    label: item.label,
    value: item.sizeBytes,
    color: index === 0 ? TEAL_RAMP[0] : TEAL_RAMP[2],
    detail: item.detail
  }))
)
const fileItems = computed(() =>
  (stats.value?.topFiles || []).map((item, index) => ({
    label: item.label,
    value: item.sizeBytes,
    color: index === 0 ? TEAL_RAMP[0] : TEAL_RAMP[2],
    detail: item.detail
  }))
)
const shareStatusItems = computed(() =>
  (stats.value?.shareStatus || []).map((slice) => ({
    label: slice.label,
    value: slice.count,
    ratio: slice.ratio,
    color: STATUS_COLORS[slice.key] || TEAL_RAMP[0]
  }))
)
const topShareItems = computed(() =>
  (stats.value?.topShares || []).map((item, index) => ({
    label: item.label,
    value: item.count,
    color: index === 0 ? TEAL_RAMP[0] : TEAL_RAMP[2],
    detail: item.detail
  }))
)
const userUsage = computed(() => stats.value?.userUsage || [])
const anomalies = computed(() => stats.value?.anomalies || [])
const recycle = computed(() => stats.value?.recycle || {})

const SHARE_STATUS_FILTER = { active: 1, expiring: 1, expired: 2, cancelled: 0, exhausted: 1 }
const drill = reactive({
  visible: false,
  title: '',
  kind: 'file',
  rows: [],
  loading: false,
  error: '',
  last: null
})

function openFileDrilldown(title, params) {
  drill.visible = true
  drill.title = title
  drill.kind = 'file'
  drill.rows = []
  drill.loading = true
  drill.error = ''
  drill.last = { kind: 'file', params }
  loadDrill()
}

function openShareDrilldown(title, params) {
  drill.visible = true
  drill.title = title
  drill.kind = 'share'
  drill.rows = []
  drill.loading = true
  drill.error = ''
  drill.last = { kind: 'share', params }
  loadDrill()
}

async function loadDrill() {
  if (!drill.last) return
  drill.loading = true
  drill.error = ''
  try {
    if (drill.last.kind === 'file') {
      const res = await searchAdminFiles({ ...drill.last.params, limit: 50 })
      drill.rows = res.data || []
    } else {
      const res = await listAdminShares({ ...drill.last.params, page: 1, size: 50 })
      drill.rows = res.data?.records || []
    }
  } catch (error) {
    drill.rows = []
    drill.error = error?.message || '明细加载失败'
  } finally {
    drill.loading = false
  }
}

function formatCount(value) {
  if (value === null || value === undefined || value === '') return '—'
  const number = Number(value)
  return Number.isFinite(number) ? new Intl.NumberFormat('zh-CN').format(number) : String(value)
}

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
    const res = await getAdminDashboard()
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

.stats-head-actions {
  display: flex;
  align-items: center;
  gap: var(--cd-space-3);
}

.stats-dashboard {
  display: flex;
  flex-direction: column;
  gap: var(--cd-space-5);
}

.kpi-bento {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--cd-space-3);
}

.bento-hero {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: var(--cd-space-2);
  grid-column: span 2;
  grid-row: span 2;
  padding: var(--cd-space-5);
  overflow: hidden;
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-lg);
  box-shadow: var(--cd-shadow-2);
}

.bento-hero::before {
  content: '';
  position: absolute;
  inset: 0 auto 0 0;
  width: 4px;
  background: var(--cd-color-primary);
}

.bento-hero__icon {
  position: absolute;
  top: var(--cd-space-4);
  right: var(--cd-space-4);
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  color: var(--cd-color-primary);
  font-size: 19px;
  background: var(--cd-color-primary-soft);
  border-radius: var(--cd-radius-md);
}

.bento-hero__label {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.bento-hero__value {
  margin: 0;
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: clamp(34px, 4.2vw, 52px);
  font-weight: 600;
  line-height: 1.04;
  letter-spacing: -0.035em;
  font-variant-numeric: tabular-nums;
}

.bento-hero__meta {
  margin: 0;
  color: var(--cd-color-ink-soft);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.bento-hero__foot {
  display: flex;
  align-items: baseline;
  gap: var(--cd-space-2);
  margin-top: auto;
  padding-top: var(--cd-space-4);
  color: var(--cd-color-ink-muted);
  font-size: 12px;
  border-top: 1px solid var(--cd-color-border);
}

.bento-hero__foot strong {
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 15px;
}

.bento-hero__note {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 11px;
}

.chart-bento {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--cd-space-4);
}

.stats-skeleton {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--cd-space-4);
  padding: var(--cd-space-2) 0;
}

.chart-bento .is-wide {
  grid-column: span 2;
}

.chart-card {
  min-width: 0;
  padding: var(--cd-space-4);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-md);
  box-shadow: var(--cd-shadow-1);
}

.chart-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--cd-space-2);
  margin-bottom: var(--cd-space-3);
}

.chart-head h3 {
  margin: 0;
  color: var(--cd-color-ink);
  font-size: 14px;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.chart-head p {
  margin: 0;
  color: var(--cd-color-ink-muted);
  font-size: 11px;
  text-align: right;
}

.stats-table-wrap {
  overflow-x: auto;
}

.stats-table {
  width: 100%;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  border-collapse: collapse;
}

.stats-table th,
.stats-table td {
  padding: 8px 10px;
  text-align: left;
  white-space: nowrap;
  border-bottom: 1px solid var(--cd-color-border);
}

.stats-table thead th {
  color: var(--cd-color-ink-muted);
  font-weight: 600;
  background: var(--cd-color-surface-muted);
}

.stats-table tbody th {
  color: var(--cd-color-ink-soft);
  font-weight: 500;
}

.stats-table td:nth-child(2),
.stats-table td:nth-child(3) {
  font-family: var(--cd-font-mono);
}

.usage-cell {
  display: flex;
  align-items: center;
  gap: var(--cd-space-2);
  min-width: 140px;
}

.usage-cell .el-progress {
  flex: 1;
}

.table-empty {
  padding: var(--cd-space-5);
  color: var(--cd-color-ink-muted);
  text-align: center;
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

.recycle-figures {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--cd-space-4);
}

.recycle-label {
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.recycle-figures strong {
  display: block;
  margin-top: 4px;
  color: var(--cd-color-ink);
  font-family: var(--cd-font-mono);
  font-size: 22px;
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
  .chart-bento {
    grid-template-columns: 1fr;
  }

  .stats-skeleton {
    grid-template-columns: 1fr;
  }

  .chart-bento .is-wide {
    grid-column: auto;
  }

  .kpi-bento {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .bento-hero {
    grid-column: span 2;
    grid-row: auto;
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

  .stats-head-actions {
    width: 100%;
    justify-content: space-between;
  }

  .stats-stamp {
    white-space: normal;
  }

  .kpi-bento {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .bento-hero {
    grid-column: span 2;
  }

  .chart-head {
    flex-direction: column;
    align-items: flex-start;
  }

  .chart-head p {
    text-align: left;
  }

  .pager :deep(.el-pagination__sizes) {
    display: none;
  }
}

@media (max-width: 600px) {
  .kpi-bento {
    grid-template-columns: 1fr;
  }

  .bento-hero {
    grid-column: span 1;
  }
}
</style>
