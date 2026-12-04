<template>
  <div class="share-page">
    <div class="share-card" id="main-content" tabindex="-1" v-loading="loading">
      <el-result v-if="loadError" icon="warning" :title="loadError.title" :sub-title="loadError.message">
        <template #extra>
          <el-button type="primary" @click="reload">重新加载</el-button>
          <el-button @click="goHome">返回首页</el-button>
        </template>
      </el-result>

      <template v-else-if="meta">
        <div class="brand">
          <span class="brand-logo" aria-hidden="true">
            <svg class="cd-icon-enter" :style="{ '--cd-icon-delay': '0ms' }" viewBox="0 0 32 32" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M9 23h14a5 5 0 0 0 .6-9.96A8.5 8.5 0 0 0 9.2 12.6 5.5 5.5 0 0 0 9 23Z" />
            </svg>
          </span>
          <div>
            <h1 class="brand-title">个人云盘 · 文件分享</h1>
            <div class="brand-sub">分享者：{{ meta.ownerNickname || '-' }}</div>
          </div>
        </div>

        <div class="file-card">
          <div class="file-icon cd-icon-enter" :style="{ '--cd-icon-delay': '80ms' }">
            <el-icon v-if="meta.targetType === 2"><Folder /></el-icon>
            <el-icon v-else><Document /></el-icon>
          </div>
          <div class="file-info">
            <div class="file-name">{{ displayName }}</div>
            <div class="file-meta">
              <el-tag size="small" effect="plain">{{ permissionText(meta.permission) }}</el-tag>
              <span v-if="meta.fileSize !== null && meta.fileSize !== undefined">{{ formatSize(meta.fileSize) }}</span>
              <span>有效期：{{ expireText }}</span>
              <span v-if="meta.expireTime" class="expire-abs">（{{ formatTime(meta.expireTime) }} 到期）</span>
            </div>
          </div>
        </div>

        <div v-if="meta.needExtractCode && !accessToken" class="verify-box">
          <div class="verify-title">
            <el-icon class="cd-icon-enter" :style="{ '--cd-icon-delay': '160ms' }"><Lock /></el-icon>
            <span>该分享需要提取码</span>
          </div>
          <div class="verify-row">
            <el-input
              v-model="extractCode"
              maxlength="4"
              inputmode="numeric"
              autocomplete="one-time-code"
              placeholder="请输入 4 位提取码"
              aria-label="提取码"
              aria-describedby="extract-code-tip"
              :aria-invalid="!!verifyTip"
              class="verify-input"
              @keyup.enter="verify"
            />
            <el-button type="primary" :loading="verifying" @click="verify">验证</el-button>
          </div>
          <div v-if="verifyTip" id="extract-code-tip" class="verify-tip" role="alert" aria-live="polite">
            {{ verifyTip }}
          </div>
        </div>

        <template v-else>
          <div v-if="meta.targetType === 1" class="actions">
            <el-button type="primary" :icon="View" @click="openPreview(null)">在线预览</el-button>
            <el-button v-if="meta.permission === 'DOWNLOAD'" :icon="Download" @click="openDownload(null)">
              下载文件
            </el-button>
          </div>

          <template v-else>
            <div class="section-title">文件夹内容</div>
            <div v-if="meta.permission === 'DOWNLOAD'" class="zip-row">
              <el-button :icon="Download" :loading="zipLoading" @click="downloadZip">打包下载整个文件夹</el-button>
            </div>
            <AppErrorState v-if="itemsError" :message="itemsError" @retry="loadItems" />
            <div v-else class="table-scroll">
              <el-table v-loading="itemsLoading" :data="items" size="small" max-height="360">
              <el-table-column label="名称" min-width="220" show-overflow-tooltip>
                <template #default="{ row }">
                  <el-icon class="item-icon" :class="{ folder: row.isFolder }">
                    <Folder v-if="row.isFolder" />
                    <Document v-else />
                  </el-icon>
                  <span>{{ row.name }}</span>
                </template>
              </el-table-column>
              <el-table-column label="大小" width="100">
                <template #default="{ row }">{{ row.isFolder ? '-' : formatSize(row.size) }}</template>
              </el-table-column>
              <el-table-column label="创建时间" width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="180" fixed="right">
                <template #default="{ row }">
                  <template v-if="!row.isFolder">
                    <el-button link type="primary" @click="openPreview(row.fileId)">预览</el-button>
                    <el-button
                      v-if="meta.permission === 'DOWNLOAD'"
                      link
                      type="primary"
                      @click="openDownload(row.fileId)"
                    >
                      下载
                    </el-button>
                  </template>
                  <span v-else class="muted">文件夹</span>
                </template>
              </el-table-column>
              <template #empty>
                <el-empty description="文件夹为空" :image-size="60" />
              </template>
              </el-table>
            </div>

            <div v-if="meta.permission === 'UPLOAD'" class="upload-box">
              <div class="section-title">向该文件夹上传文件</div>
              <div class="upload-row">
                <el-button type="primary" :loading="uploading" :icon="Upload" @click="chooseUpload">
                  选择文件上传
                </el-button>
                <span class="muted">访客投递的文件会保存到分享者的文件夹中</span>
                <input ref="uploadInput" type="file" class="hidden-input" @change="onUploadChange" />
              </div>
              <el-progress v-if="uploading" :percentage="uploadPercent" aria-label="上传进度" class="upload-progress" />
            </div>
          </template>
        </template>

        <div class="footer-tip">由个人云盘提供文件存储与分享服务</div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Document, Download, Folder, Lock, Upload, View } from '@element-plus/icons-vue'
import {
  resolveShareAccessUrl,
  downloadShareZip,
  getShareItems,
  getSharePublic,
  uploadToShare,
  verifyExtractCode
} from '../api/share'
import { formatSize, formatTime } from '../utils/format'
import { ensureBlob, saveBlob } from '../utils/download'
import { AppErrorState } from '../components/ui'

const SHARE_ERROR_MESSAGES = {
  40001: '分享不存在或已被删除',
  40002: '提取码错误，请重新输入',
  40003: '分享已过期或已被取消',
  40004: '该分享的下载次数已用完',
  40005: '当前分享不允许该操作',
  40006: '提取码尝试次数过多，请 10 分钟后再试',
  40007: '操作过于频繁，请稍后再试'
}

const route = useRoute()
const router = useRouter()
const code = String(route.params.code || '')

const loading = ref(false)
const loadError = ref(null)
const meta = ref(null)
const extractCode = ref('')
const verifying = ref(false)
const verifyTip = ref('')
const accessToken = ref('')
const items = ref([])
const itemsLoading = ref(false)
const itemsError = ref('')
const uploading = ref(false)
const uploadPercent = ref(0)
const uploadInput = ref(null)
const zipLoading = ref(false)
let uploadController = null

const ticketKey = 'cloud_drive_share_ticket_' + code

function permissionText(permission) {
  return { PREVIEW: '仅预览', DOWNLOAD: '可下载', UPLOAD: '可上传' }[permission] || permission || '-'
}

/** 后端时间为 yyyy-MM-dd HH:mm:ss（Asia/Shanghai），把空格换成 T 以兼容 Safari */
function parseServerTime(value) {
  if (!value) return null
  const time = new Date(String(value).replace(' ', 'T')).getTime()
  return Number.isNaN(time) ? null : time
}

const displayName = computed(() => {
  if (meta.value?.needExtractCode && !accessToken.value) return '受保护分享'
  return meta.value?.fileName || (meta.value?.targetType === 2 ? '文件夹分享' : '文件分享')
})

/** FR-04-05：剩余有效期（永久 / 已过期 / 剩余 X 天 Y 小时 / 剩余 Y 小时 Z 分钟 / 剩余 Z 分钟） */
const expireText = computed(() => {
  if (meta.value?.needExtractCode && !accessToken.value) return '提取码验证后显示'
  const raw = meta.value?.expireTime
  if (!raw) return '永久有效'
  const target = parseServerTime(raw)
  if (target === null) return '有效期未知'
  const diff = target - Date.now()
  if (diff <= 0) return '已过期'
  const totalMinutes = Math.ceil(diff / 60000)
  const days = Math.floor(totalMinutes / 1440)
  const hours = Math.floor((totalMinutes % 1440) / 60)
  const minutes = totalMinutes % 60
  if (days > 0) return '剩余 ' + days + ' 天 ' + hours + ' 小时'
  if (hours > 0) return '剩余 ' + hours + ' 小时 ' + minutes + ' 分钟'
  return '剩余 ' + minutes + ' 分钟'
})

function resolveError(error) {
  const message = SHARE_ERROR_MESSAGES[error?.code] || error?.message || '分享加载失败，请稍后重试'
  const title = [40001, 40003].includes(error?.code) ? '分享已不可用' : '无法访问分享'
  return { title, message }
}

function restoreTicket() {
  try {
    const raw = sessionStorage.getItem(ticketKey)
    if (!raw) return
    const saved = JSON.parse(raw)
    if (saved?.token && saved.expireAt && saved.expireAt > Date.now()) {
      accessToken.value = saved.token
    } else {
      sessionStorage.removeItem(ticketKey)
    }
  } catch {
    sessionStorage.removeItem(ticketKey)
  }
}

function saveTicket(token, expiresIn) {
  accessToken.value = token
  try {
    sessionStorage.setItem(
      ticketKey,
      JSON.stringify({ token, expireAt: Date.now() + (Number(expiresIn) || 1800) * 1000 })
    )
  } catch {
    // sessionStorage 不可用时仅保留内存态
  }
}

function clearTicket() {
  accessToken.value = ''
  try {
    sessionStorage.removeItem(ticketKey)
  } catch {
    // sessionStorage 不可用时忽略
  }
}

async function loadMeta() {
  loading.value = true
  loadError.value = null
  try {
    const res = await getSharePublic(code, accessToken.value || null, { silent: true })
    meta.value = res.data || null
    verifyTip.value = ''
    if (!meta.value) {
      loadError.value = { title: '分享已不可用', message: '分享不存在或已被删除' }
      return
    }
    // 无提取码分享可直接访问；有提取码但本地已有未过期票据时同样直接加载内容
    if (!meta.value.needExtractCode || accessToken.value) {
      await afterAccessReady()
    }
  } catch (error) {
    if (error?.code === 40002 && accessToken.value) {
      // 本地票据已失效：清除后回到最小元数据与提取码输入态
      clearTicket()
      await loadMeta()
      return
    }
    loadError.value = resolveError(error)
  } finally {
    loading.value = false
  }
}

function reload() {
  loadMeta()
}

function goHome() {
  router.push('/')
}

async function afterAccessReady() {
  if (meta.value?.targetType === 2) {
    await loadItems()
  }
}

async function verify() {
  const value = extractCode.value.trim()
  if (!/^\d{4}$/.test(value)) {
    verifyTip.value = '请输入 4 位数字提取码'
    return
  }
  verifying.value = true
  verifyTip.value = ''
  try {
    const res = await verifyExtractCode(code, { extractCode: value }, { silent: true })
    saveTicket(res.data?.accessToken, res.data?.expiresIn)
    ElMessage.success('提取码验证成功')
    await loadMeta()
  } catch (error) {
    const message = SHARE_ERROR_MESSAGES[error?.code] || error?.message || '验证失败，请稍后重试'
    verifyTip.value = message
    ElMessage.error(message)
  } finally {
    verifying.value = false
  }
}

async function loadItems() {
  itemsLoading.value = true
  itemsError.value = ''
  try {
    const res = await getShareItems(code, accessToken.value || null, { silent: true })
    items.value = res.data || []
  } catch (error) {
    const message = SHARE_ERROR_MESSAGES[error?.code] || error?.message || '加载文件夹内容失败'
    itemsError.value = message
    if (error?.code === 40002 && meta.value?.needExtractCode) {
      // 访问票据无效或已过期：清空本地凭证，让提取码输入框重新出现
      clearTicket()
      verifyTip.value = error?.message || SHARE_ERROR_MESSAGES[40002]
      itemsError.value = ''
    } else {
      ElMessage.error(message)
    }
    items.value = []
  } finally {
    itemsLoading.value = false
  }
}

async function openAccess(action, fileId) {
  // UI-01 / F6：先同步打开空白页，避免 await 之后被浏览器拦截；
  // 取 URL 失败（如 40004）时关闭空白页并在当前页 toast，不把 JSON 留给用户。
  const popup = window.open('about:blank', '_blank')
  if (popup) {
    popup.opener = null
    if (popup.document?.body) {
      popup.document.title = '正在打开文件'
      popup.document.body.textContent = '正在打开文件，请稍候…'
    }
  }
  try {
    const url = await resolveShareAccessUrl(code, action, {
      accessToken: accessToken.value || null,
      fileId: fileId === undefined ? undefined : fileId
    }, { silent: true })
    if (!url) throw new Error('未获取到文件访问地址')
    if (popup) {
      popup.location.replace(url)
    } else {
      window.location.assign(url)
    }
  } catch (error) {
    if (popup) popup.close()
    const message = SHARE_ERROR_MESSAGES[error?.code] || error?.message || '文件访问失败，请稍后重试'
    ElMessage.error(message)
  }
}

function openPreview(fileId) {
  openAccess('preview', fileId)
}

function openDownload(fileId) {
  openAccess('download', fileId)
}

async function downloadZip() {
  zipLoading.value = true
  try {
    const blob = await ensureBlob(await downloadShareZip(code, accessToken.value || null))
    saveBlob(blob, `share-${code}.zip`)
    ElMessage.success('打包下载已开始')
  } catch (error) {
    const message = SHARE_ERROR_MESSAGES[error?.code] || error?.message || '打包下载失败'
    ElMessage.error(message)
  } finally {
    zipLoading.value = false
  }
}

function chooseUpload() {
  uploadInput.value.value = ''
  uploadInput.value.click()
}

function onUploadChange(event) {
  const file = event.target.files?.[0]
  if (!file) return
  uploadFile(file)
}

async function uploadFile(file) {
  uploadController = new AbortController()
  uploading.value = true
  uploadPercent.value = 0
  try {
    const form = new FormData()
    form.append('file', file, file.name)
    await uploadToShare(code, form, {
      accessToken: accessToken.value || undefined,
      signal: uploadController.signal,
      silent: true,
      onUploadProgress: (event) => {
        if (event.total) {
          uploadPercent.value = Math.min(99, Math.round((event.loaded / event.total) * 100))
        }
      }
    })
    uploadPercent.value = 100
    ElMessage.success('上传成功：' + file.name)
    await loadItems()
  } catch (error) {
    if (error?.name === 'CanceledError' || error?.code === 'ERR_CANCELED') return
    const message = SHARE_ERROR_MESSAGES[error?.code] || error?.message || '上传失败，请稍后重试'
    ElMessage.error(message)
  } finally {
    uploading.value = false
    uploadController = null
  }
}

onMounted(() => {
  restoreTicket()
  loadMeta()
})

onBeforeUnmount(() => {
  if (uploadController) {
    uploadController.abort()
    uploadController = null
  }
})
</script>

<style scoped>
.share-page {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  min-height: 100%;
  padding: 48px 16px;
  background: linear-gradient(135deg, #409eff 0%, #6a5acd 100%);
}

.share-card {
  width: min(760px, 100%);
  min-height: 260px;
  padding: 28px 32px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.18);
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}

.brand-logo {
  font-size: 34px;
  line-height: 1;
}

.brand-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.brand-sub {
  margin-top: 2px;
  font-size: 12px;
  color: #909399;
}

.file-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px;
  background: #f5f7fa;
  border-radius: 8px;
}

.file-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 46px;
  height: 46px;
  font-size: 24px;
  color: #409eff;
  background: #ecf5ff;
  border-radius: 8px;
}

.file-name {
  font-size: 16px;
  font-weight: 500;
  word-break: break-all;
}

.file-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 6px;
  font-size: 12px;
  color: #909399;
}

.expire-abs {
  color: #c0c4cc;
}

.verify-box {
  margin-top: 22px;
  padding: 18px;
  background: #fdf6ec;
  border-radius: 8px;
}

.verify-title {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 12px;
  font-weight: 500;
  color: #b88230;
}

.verify-row {
  display: flex;
  gap: 10px;
}

.verify-input {
  width: 220px;
}

.verify-tip {
  margin-top: 10px;
  font-size: 12px;
  color: #f56c6c;
}

.actions {
  display: flex;
  gap: 12px;
  margin-top: 22px;
}

.section-title {
  margin: 22px 0 10px;
  font-size: 14px;
  font-weight: 600;
}

.item-icon {
  margin-right: 6px;
  color: #909399;
  vertical-align: middle;
}

.item-icon.folder {
  color: #e6a23c;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.upload-box {
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed #ebeef5;
}

.upload-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.hidden-input {
  display: none;
}

.upload-progress {
  margin-top: 12px;
}

.footer-tip {
  margin-top: 26px;
  text-align: center;
  font-size: 12px;
  color: #c0c4cc;
}

/* F1/F5/F6: calm utility palette, readable metadata and mobile-first share card. */
.share-page {
  min-height: 100dvh;
  background: var(--cd-color-bg);
}

.share-card {
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-lg);
  box-shadow: var(--cd-shadow-2);
}

.brand-logo {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  color: var(--cd-color-primary);
  background: var(--cd-color-primary-soft);
  border-radius: var(--cd-radius-md);
}

.brand-logo svg {
  width: 26px;
  height: 26px;
}

.brand-sub,
.file-meta,
.expire-abs,
.muted,
.footer-tip {
  color: var(--cd-color-ink-muted);
}

.file-meta,
.footer-tip {
  font-size: 12px;
}

.verify-tip {
  color: var(--cd-color-danger);
}

.verify-row,
.actions,
.upload-row {
  flex-wrap: wrap;
}

.table-scroll {
  width: 100%;
  overflow-x: auto;
}

.table-scroll .el-table {
  min-width: 660px;
}

.upload-progress {
  max-width: 100%;
}

@media (max-width: 600px) {
  .share-page {
    padding: var(--cd-space-4) var(--cd-space-3);
  }

  .share-card {
    padding: var(--cd-space-4);
  }

  .brand {
    align-items: flex-start;
  }

  .brand-title {
    font-size: 16px;
  }

  .file-card {
    align-items: flex-start;
  }

  .verify-input {
    width: 100%;
  }

  .verify-row .el-button {
    width: 100%;
  }

  .actions .el-button {
    flex: 1 1 140px;
  }

  .upload-row .el-button {
    width: 100%;
  }
}
</style>
