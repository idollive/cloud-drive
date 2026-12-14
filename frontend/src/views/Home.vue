<template>
  <el-container class="home" :class="{ 'is-sidebar-open': sidebarOpen }">
    <button
      v-if="sidebarOpen"
      type="button"
      class="sidebar-scrim"
      aria-label="关闭导航"
      @click="sidebarOpen = false"
    />

    <el-aside
      :width="sidebarCollapsed ? '0px' : '250px'"
      class="sidebar"
      :class="{ 'is-open': sidebarOpen, 'is-collapsed': sidebarCollapsed }"
    >
      <button type="button" class="sidebar-close" aria-label="关闭导航" @click="sidebarOpen = false">
        <el-icon><Close /></el-icon>
      </button>

      <div class="logo">
        <span class="logo-icon" aria-hidden="true">
          <svg viewBox="0 0 32 32" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M9 23h14a5 5 0 0 0 .6-9.96A8.5 8.5 0 0 0 9.2 12.6 5.5 5.5 0 0 0 9 23Z" />
          </svg>
        </span>
        <span>个人云盘</span>
      </div>

      <button
        type="button"
        class="sidebar-collapse"
        aria-label="收起侧栏"
        title="收起侧栏"
        @click="sidebarCollapsed = true"
      >
        <el-icon><Fold /></el-icon>
      </button>

      <nav class="menu-block" aria-label="主导航">
        <button
          type="button"
          class="menu-item"
          :class="{ active: !searchMode && currentFolderId === 0 }"
          :aria-current="!searchMode && currentFolderId === 0 ? 'page' : undefined"
          @click="goFolder(0)"
        >
          <el-icon class="cd-icon-enter" :style="{ '--cd-icon-delay': '0ms' }"><HomeFilled /></el-icon>
          <span>我的文件</span>
        </button>
        <button type="button" class="menu-item" @click="recycleVisible = true">
          <el-icon class="cd-icon-enter" :style="{ '--cd-icon-delay': '60ms' }"><Delete /></el-icon>
          <span>回收站</span>
        </button>
        <button type="button" class="menu-item" @click="router.push('/shares')">
          <el-icon class="cd-icon-enter" :style="{ '--cd-icon-delay': '120ms' }"><Share /></el-icon>
          <span>我的分享</span>
        </button>
        <button type="button" class="menu-item" @click="router.push('/space')">
          <el-icon class="cd-icon-enter" :style="{ '--cd-icon-delay': '180ms' }"><DataLine /></el-icon>
          <span>空间概览</span>
        </button>
        <button v-if="isAdmin" type="button" class="menu-item" @click="router.push('/admin')">
          <el-icon class="cd-icon-enter" :style="{ '--cd-icon-delay': '240ms' }"><Setting /></el-icon>
          <span>系统管理</span>
        </button>
      </nav>

      <div class="tree-title">文件夹</div>
      <div class="tree-wrap">
        <el-tree
          v-if="folderTree.length"
          :data="folderTree"
          node-key="id"
          :current-node-key="currentFolderId || undefined"
          highlight-current
          default-expand-all
          :expand-on-click-node="false"
          :props="{ label: 'name', children: 'children' }"
          @node-click="(data) => goFolder(data.id)"
        >
          <template #default="{ data }">
            <span class="tree-node">
              <span class="tree-label">
                <el-icon><Folder /></el-icon>
                <span class="tree-text">{{ data.name }}</span>
              </span>
              <el-dropdown
                trigger="click"
                @command="(command) => handleFolderCommand(command, data)"
                @click.stop
              >
                <button type="button" class="more" :aria-label="'文件夹操作：' + data.name" @click.stop>
                  <el-icon><MoreFilled /></el-icon>
                </button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="rename">重命名</el-dropdown-item>
                    <el-dropdown-item command="move">移动</el-dropdown-item>
                    <el-dropdown-item command="share">分享</el-dropdown-item>
                    <el-dropdown-item command="zip">打包下载</el-dropdown-item>
                    <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </span>
          </template>
        </el-tree>
        <div v-if="!folderTree.length" class="tree-empty">暂无文件夹</div>
      </div>

      <div class="quota">
        <div class="quota-title">存储空间</div>
        <el-progress :percentage="quotaPercent" :stroke-width="8" :show-text="false" aria-label="存储空间使用率" />
        <div class="quota-text">{{ formatSize(usedBytes) }} / {{ formatSize(quotaBytes) }}</div>
      </div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-button
            class="menu-trigger cd-icon-button"
            :class="{ 'is-desktop-expand': sidebarCollapsed }"
            :icon="Menu"
            circle
            :aria-label="sidebarCollapsed ? '展开侧栏' : '打开导航'"
            @click="onMenuTrigger"
          />
          <el-breadcrumb separator="/">
            <template v-if="searchMode">
              <el-breadcrumb-item>检索结果</el-breadcrumb-item>
            </template>
            <template v-else>
              <el-breadcrumb-item v-for="crumb in breadcrumb" :key="crumb.id">
                <button type="button" class="crumb" @click="goFolder(crumb.id)">{{ crumb.name }}</button>
              </el-breadcrumb-item>
            </template>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <el-input
            v-model="keyword"
            placeholder="搜索全部文件（回车检索）"
            aria-label="搜索全部文件"
            class="search"
            clearable
            @keyup.enter="quickSearch"
            @clear="handleKeywordClear"
          >
            <template #prefix>
              <el-icon><Search /></el-icon>
            </template>
          </el-input>
          <el-dropdown @command="handleUserCommand">
            <button type="button" class="user">
              {{ userStore.userInfo?.nickname || '用户' }}
              <el-icon><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人资料</el-dropdown-item>
                <el-dropdown-item command="shares">我的分享</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main id="main-content" class="main" tabindex="-1">
        <h1 class="sr-only">我的文件</h1>
        <div class="toolbar">
          <div class="toolbar-group">
            <AppButton type="primary" @click="openUpload">
              <el-icon><Upload /></el-icon>
              <span>上传文件</span>
            </AppButton>
            <AppButton @click="createFolderDialog">
              <el-icon><Plus /></el-icon>
              <span>新建文件夹</span>
            </AppButton>
            <AppButton @click="createFileVisible = true">
              <el-icon><Document /></el-icon>
              <span>新建文件</span>
            </AppButton>
          </div>
          <div class="toolbar-group">
            <el-button @click="toggleSearchPanel">
              <el-icon><Search /></el-icon>
              <span>高级检索</span>
            </el-button>
            <el-button @click="openTagManage">
              <el-icon><PriceTag /></el-icon>
              <span>标签管理</span>
            </el-button>
            <el-button
              text
              class="cd-icon-button"
              :icon="Refresh"
              aria-label="刷新文件列表"
              @click="refreshAll"
            />
          </div>
          <span class="toolbar-tip">支持秒传、断点续传、版本回滚、标签检索与文件分享</span>
        </div>

        <el-card v-if="searchOpen || searchMode" shadow="never" class="search-card">
          <el-form :inline="true" :model="searchForm" class="search-form" @submit.prevent>
            <el-form-item label="关键词">
              <el-input v-model="searchForm.keyword" placeholder="文件名关键词" clearable class="f-keyword" @keyup.enter="doSearch(1)" />
            </el-form-item>
            <el-form-item label="类型">
              <el-input v-model="searchForm.type" placeholder="如 pdf、png" clearable class="f-type" @keyup.enter="doSearch(1)" />
            </el-form-item>
            <el-form-item label="时间范围">
              <el-date-picker
                v-model="searchForm.timeRange"
                type="datetimerange"
                range-separator="至"
                start-placeholder="开始"
                end-placeholder="结束"
                value-format="YYYY-MM-DD HH:mm:ss"
                class="f-time"
              />
            </el-form-item>
            <el-form-item label="大小（MB）">
              <el-input-number v-model="searchForm.sizeMinMb" :min="0" :controls="false" placeholder="最小" class="f-size" />
              <span class="size-sep">-</span>
              <el-input-number v-model="searchForm.sizeMaxMb" :min="0" :controls="false" placeholder="最大" class="f-size" />
            </el-form-item>
            <el-form-item label="标签">
              <el-select
                v-model="searchForm.tagId"
                clearable
                filterable
                aria-label="按标签筛选"
                :disabled="!tags.length"
                :placeholder="tags.length ? '全部标签' : '暂无标签'"
                class="f-tag"
                @change="onTagChange"
                @clear="onTagChange"
              >
                <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="Number(tag.id)">
                  <span class="tag-dot" :style="{ background: tag.color || '#409eff' }" />
                  <span>{{ tag.name }}</span>
                </el-option>
                <template #empty>
                  <div class="tag-empty">暂无标签，可先到「标签管理」创建</div>
                </template>
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="doSearch(1)">搜索</el-button>
              <el-button @click="resetSearch">重置</el-button>
              <el-button v-if="searchMode" text @click="exitSearch">返回文件夹浏览</el-button>
            </el-form-item>
          </el-form>
        </el-card>

        <el-card shadow="never" class="content-card">
          <div v-if="selectedFiles.length" class="batch-bar" role="region" aria-label="批量操作">
            <span class="batch-count">已选 {{ selectedFiles.length }} 个文件</span>
            <AppButton size="small" :loading="batchWorking" @click="batchDownloadSelected">下载 ZIP</AppButton>
            <el-button size="small" :disabled="batchWorking" @click="batchMoveVisible = true">移动</el-button>
            <el-button size="small" type="danger" plain :disabled="batchWorking" @click="batchDeleteSelected">删除</el-button>
            <el-button size="small" text @click="clearSelection">取消选择</el-button>
          </div>
          <AppErrorState v-if="loadError" :message="loadError" @retry="retryLoad" />
          <AppSkeleton v-else-if="loading && !rows.length" :rows="7" />
          <AppTable
            ref="fileTable"
            v-else
            v-loading="loading"
            :data="rows"
            row-key="key"
            @sort-change="handleSort"
            @row-dblclick="handleRowDblclick"
            @selection-change="handleSelectionChange"
          >
            <el-table-column type="selection" width="44" :selectable="(row) => row.type === 'file'" />
            <el-table-column label="名称" prop="name" min-width="260" :sortable="searchMode ? false : 'custom'">
              <template #default="{ row }">
                <span
                  class="name-cell"
                  :class="{ clickable: row.type === 'folder' }"
                  :tabindex="row.type === 'folder' ? 0 : undefined"
                  :role="row.type === 'folder' ? 'link' : undefined"
                  @click="handleRowDblclick(row)"
                  @keydown.enter="handleRowDblclick(row)"
                >
                  <el-icon :class="row.type === 'folder' ? 'folder-icon' : 'file-icon'">
                    <Folder v-if="row.type === 'folder'" />
                    <Document v-else />
                  </el-icon>
                  <span>{{ row.name }}</span>
                </span>
              </template>
            </el-table-column>
            <el-table-column v-if="searchMode" label="标签" width="200">
              <template #default="{ row }">
                <template v-if="row.tags && row.tags.length">
                  <el-tag
                    v-for="tag in row.tags"
                    :key="tag.id"
                    size="small"
                    effect="plain"
                    class="row-tag"
                    :style="tag.color ? { color: tag.color, borderColor: tag.color } : {}"
                  >
                    {{ tag.name }}
                  </el-tag>
                </template>
                <span v-else class="muted">-</span>
              </template>
            </el-table-column>
            <el-table-column label="大小" prop="size" width="110" :sortable="searchMode ? false : 'custom'">
              <template #default="{ row }">{{ row.type === 'folder' ? '-' : formatSize(row.size) }}</template>
            </el-table-column>
            <el-table-column label="修改时间" prop="updateTime" width="180" :sortable="searchMode ? false : 'custom'">
              <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="260" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.type === 'file'" link type="primary" @click="download(row)">下载</el-button>
                <el-button link type="primary" @click="renameRow(row)">重命名</el-button>
                <el-dropdown trigger="click" @command="(command) => handleRowCommand(command, row)">
                  <el-button link type="primary">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="move">移动</el-dropdown-item>
                      <el-dropdown-item v-if="row.type === 'file'" command="copy">复制</el-dropdown-item>
                      <el-dropdown-item command="share">分享</el-dropdown-item>
                      <el-dropdown-item v-if="canEditText(row)" command="edit">在线编辑</el-dropdown-item>
                      <el-dropdown-item v-if="canPreview(row)" command="preview">在线预览</el-dropdown-item>
                      <el-dropdown-item v-if="row.type === 'file'" command="tags">标签</el-dropdown-item>
                      <el-dropdown-item v-if="row.type === 'file'" command="versions">版本</el-dropdown-item>
                      <el-dropdown-item v-if="row.type === 'file'" command="overwrite">上传新版本</el-dropdown-item>
                      <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </template>
            </el-table-column>
            <template #empty>
              <AppEmpty
                :description="searchMode ? '没有匹配的文件' : keyword ? '没有匹配的文件' : '此目录暂无内容'"
                :art="searchMode || keyword ? 'search' : 'files'"
              >
                <template v-if="searchMode">
                  <el-button @click="exitSearch">返回文件夹浏览</el-button>
                </template>
                <template v-else>
                  <AppButton type="primary" @click="openUpload">上传文件</AppButton>
                  <el-button @click="createFolderDialog">新建文件夹</el-button>
                  <el-button @click="createFileVisible = true">新建文件</el-button>
                </template>
              </AppEmpty>
            </template>
          </AppTable>

          <div class="pager">
            <el-pagination
              v-model:current-page="page"
              v-model:page-size="size"
              :total="pagerTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next"
              @current-change="handlePageChange"
              @size-change="handleSizeChange"
            />
          </div>
        </el-card>
      </el-main>
    </el-container>

    <UploadDialog
      v-model="uploadVisible"
      :folder-id="currentFolderId"
      :overwrite-file="overwriteFile"
      @success="handleUploadSuccess"
    />
    <CreateFileDialog
      v-model="createFileVisible"
      :folder-id="currentFolderId"
      @success="handleCreateFileSuccess"
    />
    <MoveDialog v-model="moveVisible" :type="moveTarget.type" :item="moveTarget.item" @success="refreshAll" />
    <MoveDialog
      v-model="copyVisible"
      mode="copy"
      type="file"
      :item="copyTarget.item"
      @success="refreshAll"
    />
    <RecycleDrawer v-model="recycleVisible" @success="refreshAll" />
    <ShareCreateDialog v-model="shareVisible" :preset="sharePreset" @success="refreshAll" />
    <VersionDialog v-model="versionVisible" :file="versionFile" @success="refreshAll" />
    <TagManageDialog v-model="tagManageVisible" @changed="loadTags" />
    <FileTagDialog v-model="fileTagVisible" :file="fileTagFile" @success="onFileTagsChanged" />
    <PreviewDialog v-model="previewVisible" :file="previewFile" />
    <BatchMoveDialog v-model="batchMoveVisible" :items="selectedFiles" @success="afterBatch" />
  </el-container>
</template>

<script setup>
import { computed, defineAsyncComponent, onMounted, onUpdated, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown,
  Close,
  DataLine,
  Delete,
  Document,
  Fold,
  Folder,
  HomeFilled,
  Menu,
  MoreFilled,
  Plus,
  PriceTag,
  Refresh,
  Search,
  Setting,
  Share,
  Upload
} from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'
import { getBreadcrumb, createFolder, deleteFolder, downloadFolderZip, getFolderTree, renameFolder } from '../api/folder'
import { batchDelete, batchDownload, deleteFile, getDownloadUrl, listFiles, renameFile } from '../api/file'
import { listTags } from '../api/tag'
import { searchFiles } from '../api/search'
import { formatSize, formatTime } from '../utils/format'
import { ensureBlob, saveBlob } from '../utils/download'
import { AppButton, AppEmpty, AppErrorState, AppSkeleton, AppTable } from '../components/ui'
import UploadDialog from '../components/UploadDialog.vue'
import MoveDialog from '../components/MoveDialog.vue'
import RecycleDrawer from '../components/RecycleDrawer.vue'
import ShareCreateDialog from '../components/ShareCreateDialog.vue'
import VersionDialog from '../components/VersionDialog.vue'
import TagManageDialog from '../components/TagManageDialog.vue'
import FileTagDialog from '../components/FileTagDialog.vue'
import BatchMoveDialog from '../components/BatchMoveDialog.vue'
import CreateFileDialog from '../components/CreateFileDialog.vue'

// 预览组件按需加载：marked/DOMPurify/docx-preview 较重，避免进入首页主包拖慢首屏。
const PreviewDialog = defineAsyncComponent(() => import('../components/PreviewDialog.vue'))

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const folderTree = ref([])
const currentFolderId = ref(0)
const breadcrumb = ref([{ id: 0, name: '我的文件' }])
const files = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const sort = ref('createTime')
const order = ref('desc')
const keyword = ref('')
const loading = ref(false)
const loadError = ref('')
const sidebarOpen = ref(false)
const sidebarCollapsed = ref(false)

function onMenuTrigger() {
  if (window.matchMedia('(max-width: 900px)').matches) {
    sidebarOpen.value = true
  } else {
    sidebarCollapsed.value = false
  }
}

const uploadVisible = ref(false)
const overwriteFile = ref(null)
const createFileVisible = ref(false)

/** 新建文件成功：md/txt/csv 均直接进入在线编辑器继续编辑。 */
async function handleCreateFileSuccess(file) {
  if (file && ['md', 'txt', 'csv'].includes(file.ext)) {
    router.push('/edit/' + file.id)
    return
  }
  ElMessage.success('文件已创建')
  await refreshAll()
}
const recycleVisible = ref(false)
const moveVisible = ref(false)
const moveTarget = ref({ type: 'file', item: null })
const copyVisible = ref(false)
const copyTarget = ref({ item: null })

const shareVisible = ref(false)
const sharePreset = ref(null)
const versionVisible = ref(false)
const versionFile = ref(null)
const tagManageVisible = ref(false)
const fileTagVisible = ref(false)
const fileTagFile = ref(null)

const fileTable = ref(null)
const selectedFiles = ref([])
const batchWorking = ref(false)
const batchMoveVisible = ref(false)
const previewVisible = ref(false)
const previewFile = ref(null)

// 高级检索
const searchOpen = ref(false)
const searchMode = ref(false)
const searchResults = ref([])
const searchTotal = ref(0)
const tags = ref([])
const searchForm = reactive({
  keyword: '',
  type: '',
  timeRange: [],
  sizeMinMb: null,
  sizeMaxMb: null,
  tagId: null
})

const isAdmin = computed(() => userStore.userInfo?.role === 'ADMIN')
const quotaBytes = computed(() => userStore.userInfo?.quotaBytes || 0)
const usedBytes = computed(() => userStore.userInfo?.usedBytes || 0)
const quotaPercent = computed(() =>
  quotaBytes.value ? Math.min(100, Math.round((usedBytes.value / quotaBytes.value) * 100)) : 0
)
const pagerTotal = computed(() => (searchMode.value ? searchTotal.value : total.value))

function findFolder(nodes, id) {
  for (const node of nodes) {
    if (node.id === id) return node
    const hit = findFolder(node.children || [], id)
    if (hit) return hit
  }
  return null
}

const currentChildren = computed(() => {
  if (currentFolderId.value === 0) return folderTree.value
  const node = findFolder(folderTree.value, currentFolderId.value)
  return node ? node.children || [] : []
})

const rows = computed(() => {
  if (searchMode.value) {
    return searchResults.value.map((file) => ({
      key: 'file-' + file.id,
      id: file.id,
      type: 'file',
      name: file.name,
      size: file.size,
      updateTime: file.updateTime,
      folderId: file.folderId,
      tags: file.tags || []
    }))
  }
  const folderRows = currentChildren.value.map((folder) => ({
    key: 'folder-' + folder.id,
    id: folder.id,
    type: 'folder',
    name: folder.name,
    size: null,
    updateTime: folder.updateTime
  }))
  const fileRows = files.value.map((file) => ({
    key: 'file-' + file.id,
    id: file.id,
    type: 'file',
    name: file.name,
    size: file.size,
    updateTime: file.updateTime,
    folderId: file.folderId,
    sha256: file.sha256,
    tags: file.tags || []
  }))
  return [...folderRows, ...fileRows]
})

async function loadTree() {
  const res = await getFolderTree()
  folderTree.value = res.data || []
  if (currentFolderId.value !== 0 && !findFolder(folderTree.value, currentFolderId.value)) {
    currentFolderId.value = 0
    breadcrumb.value = [{ id: 0, name: '我的文件' }]
  }
}

async function loadBreadcrumb() {
  if (currentFolderId.value === 0) {
    breadcrumb.value = [{ id: 0, name: '我的文件' }]
    return
  }
  const res = await getBreadcrumb(currentFolderId.value)
  const list = res.data || []
  breadcrumb.value = list.length && list[0].id === 0 ? list : [{ id: 0, name: '我的文件' }, ...list]
}

async function loadFiles() {
  if (searchMode.value) return
  loading.value = true
  loadError.value = ''
  try {
    const res = await listFiles({
      folderId: currentFolderId.value,
      keyword: keyword.value.trim() || undefined,
      page: page.value,
      size: size.value,
      sort: sort.value,
      order: order.value
    })
    files.value = res.data?.records || []
    total.value = res.data?.total || 0
  } catch (error) {
    loadError.value = error?.message || '文件列表加载失败'
  } finally {
    loading.value = false
  }
}

async function loadTags() {
  try {
    const res = await listTags()
    tags.value = res.data || []
  } catch {
    tags.value = []
  }
}

async function syncUser() {
  try {
    await userStore.fetchMe()
  } catch {
    // 忽略刷新失败
  }
}

async function refreshAll() {
  loadError.value = ''
  try {
    if (searchMode.value) {
      await doSearch()
      return
    }
    await Promise.all([loadTree(), loadBreadcrumb(), loadFiles(), syncUser()])
  } catch (error) {
    loadError.value = error?.message || '文件空间加载失败'
  }
}

function retryLoad() {
  loadError.value = ''
  if (searchMode.value) {
    doSearch()
  } else {
    refreshAll()
  }
}

function goFolder(id) {
  searchMode.value = false
  searchOpen.value = false
  keyword.value = ''
  currentFolderId.value = id
  page.value = 1
  sidebarOpen.value = false
  loadBreadcrumb()
  loadFiles()
}

function handlePageChange() {
  if (searchMode.value) {
    doSearch()
  } else {
    loadFiles()
  }
}

function handleSizeChange() {
  page.value = 1
  if (searchMode.value) {
    doSearch()
  } else {
    loadFiles()
  }
}

function handleSort({ prop, order: sortOrder }) {
  if (searchMode.value) return
  sort.value = prop || 'createTime'
  order.value = sortOrder === 'ascending' ? 'asc' : 'desc'
  page.value = 1
  loadFiles()
}

function handleRowDblclick(row) {
  if (row.type === 'folder') {
    goFolder(row.id)
  }
}

// ---------- 上传 ----------
function openUpload() {
  overwriteFile.value = null
  uploadVisible.value = true
}

/** 覆盖上传：以当前行文件为目标，init/merge 都带同一 fileId，生成新版本 */
function openOverwrite(row) {
  overwriteFile.value = {
    id: row.id,
    name: row.name,
    size: row.size,
    folderId: row.folderId
  }
  uploadVisible.value = true
}

async function handleUploadSuccess() {
  await refreshAll()
}

// ---------- 检索 ----------
function toggleSearchPanel() {
  searchOpen.value = !searchOpen.value
  if (searchOpen.value) {
    loadTags()
  }
}

function quickSearch() {
  const value = keyword.value.trim()
  searchForm.keyword = value
  searchOpen.value = true
  loadTags()
  doSearch(1)
}

function handleKeywordClear() {
  if (searchMode.value) {
    exitSearch()
  } else {
    loadFiles()
  }
}

function onTagChange() {
  // 已在检索结果中时，切换标签立即重新检索；否则等待点击「搜索」
  if (searchMode.value) {
    doSearch(1)
  }
}

function mbToBytes(value) {
  if (value === null || value === undefined || value === '') return undefined
  return Math.round(Number(value) * 1024 * 1024)
}

async function doSearch(resetPage) {
  if (resetPage) page.value = 1
  searchMode.value = true
  searchOpen.value = true
  loading.value = true
  loadError.value = ''
  try {
    const range = searchForm.timeRange || []
    const res = await searchFiles({
      keyword: searchForm.keyword.trim() || undefined,
      type: searchForm.type.trim() || undefined,
      startTime: range[0] || undefined,
      endTime: range[1] || undefined,
      sizeMin: mbToBytes(searchForm.sizeMinMb),
      sizeMax: mbToBytes(searchForm.sizeMaxMb),
      tagId:
        searchForm.tagId === null || searchForm.tagId === undefined || searchForm.tagId === ''
          ? undefined
          : Number(searchForm.tagId),
      page: page.value,
      size: size.value
    })
    searchResults.value = res.data?.records || []
    searchTotal.value = res.data?.total || 0
  } catch (error) {
    loadError.value = error?.message || '检索失败'
  } finally {
    loading.value = false
  }
}

function exitSearch() {
  searchMode.value = false
  searchOpen.value = false
  keyword.value = ''
  searchForm.keyword = ''
  searchForm.type = ''
  searchForm.timeRange = []
  searchForm.sizeMinMb = null
  searchForm.sizeMaxMb = null
  searchForm.tagId = null
  page.value = 1
  loadBreadcrumb()
  loadFiles()
}

function resetSearch() {
  searchForm.keyword = ''
  searchForm.type = ''
  searchForm.timeRange = []
  searchForm.sizeMinMb = null
  searchForm.sizeMaxMb = null
  searchForm.tagId = null
  keyword.value = ''
  if (searchMode.value) {
    doSearch(1)
  }
}

// ---------- 行操作 ----------
async function createFolderDialog() {
  const result = await ElMessageBox.prompt('请输入文件夹名称', '新建文件夹', {
    inputPattern: /^\S{1,100}$/,
    inputErrorMessage: '名称不能为空且不超过 100 个字符'
  })
  await createFolder({ parentId: currentFolderId.value, name: result.value })
  ElMessage.success('文件夹已创建')
  await loadTree()
}

async function renameRow(row) {
  const result = await ElMessageBox.prompt('请输入新名称', '重命名', {
    inputValue: row.name,
    inputPattern: /^.{1,255}$/,
    inputErrorMessage: '名称不能为空且不超过 255 个字符'
  })
  if (result.value === row.name) return
  if (row.type === 'folder') {
    await renameFolder(row.id, result.value)
  } else {
    await renameFile(row.id, result.value)
  }
  ElMessage.success('重命名成功')
  await refreshAll()
}

function openMove(row) {
  moveTarget.value = { type: row.type, item: { id: row.id, name: row.name } }
  moveVisible.value = true
}

function openCopy(row) {
  copyTarget.value = { item: { id: row.id, name: row.name } }
  copyVisible.value = true
}

function openShare(row) {
  sharePreset.value = {
    targetType: row.type === 'folder' ? 2 : 1,
    targetId: row.id,
    name: row.name,
    folderId: row.folderId
  }
  shareVisible.value = true
}

function openVersions(row) {
  versionFile.value = { id: row.id, name: row.name }
  versionVisible.value = true
}

function openFileTags(row) {
  fileTagFile.value = { id: row.id, name: row.name }
  fileTagVisible.value = true
}

async function onFileTagsChanged() {
  await refreshAll()
  await loadTags()
}

function openTagManage() {
  tagManageVisible.value = true
  loadTags()
}

async function deleteRow(row) {
  const tip =
    row.type === 'folder'
      ? '删除文件夹「' + row.name + '」及其中全部内容？可在回收站恢复。'
      : '删除文件「' + row.name + '」？可在回收站恢复。'
  await ElMessageBox.confirm(tip, '删除确认', { type: 'warning' })
  if (row.type === 'folder') {
    await deleteFolder(row.id)
  } else {
    await deleteFile(row.id)
  }
  ElMessage.success('已移入回收站')
  await refreshAll()
}

async function handleRowCommand(command, row) {
  if (command === 'move') {
    openMove(row)
  } else if (command === 'copy') {
    openCopy(row)
  } else if (command === 'share') {
    openShare(row)
  } else if (command === 'preview') {
    openPreview(row)
  } else if (command === 'edit' && canEditText(row)) {
    router.push('/edit/' + row.id)
  } else if (command === 'tags') {
    openFileTags(row)
  } else if (command === 'versions') {
    openVersions(row)
  } else if (command === 'overwrite') {
    openOverwrite(row)
  } else if (command === 'delete') {
    await deleteRow(row)
  }
}

async function handleFolderCommand(command, data) {
  if (command === 'rename') {
    await renameRow({ type: 'folder', id: data.id, name: data.name })
  } else if (command === 'move') {
    openMove({ type: 'folder', id: data.id, name: data.name })
  } else if (command === 'share') {
    openShare({ type: 'folder', id: data.id, name: data.name })
  } else if (command === 'zip') {
    await downloadFolder(data)
  } else if (command === 'delete') {
    await deleteRow({ type: 'folder', id: data.id, name: data.name })
  }
}

async function download(row) {
  const res = await getDownloadUrl(row.id)
  const url = res.data?.url
  if (!url) return
  const link = document.createElement('a')
  link.href = url
  link.target = '_blank'
  link.rel = 'noopener'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
}

const PREVIEWABLE = /\.(png|jpe?g|gif|webp|bmp|svg|avif|pdf|mp4|mp3|txt|md|csv|docx)$/i

function canPreview(row) {
  return row?.type === 'file' && PREVIEWABLE.test(row.name || '')
}

function canEditText(row) {
  return row?.type === 'file' && /\.(md|txt|csv)$/i.test(row.name || '')
}

function openPreview(row) {
  previewFile.value = { id: row.id, name: row.name }
  previewVisible.value = true
}

async function downloadFolder(data) {
  try {
    const blob = await ensureBlob(await downloadFolderZip(data.id))
    saveBlob(blob, (data.name || 'folder') + '.zip')
    ElMessage.success('打包下载已开始')
  } catch (error) {
    ElMessage.error(error?.message || '打包下载失败')
  }
}

function handleSelectionChange(rows) {
  selectedFiles.value = (rows || []).filter((row) => row.type === 'file')
}

function clearSelection() {
  selectedFiles.value = []
  fileTable.value?.clearSelection?.()
}

async function afterBatch() {
  clearSelection()
  await refreshAll()
}

async function batchDownloadSelected() {
  const ids = selectedFiles.value.map((item) => item.id)
  if (!ids.length) return
  batchWorking.value = true
  try {
    const blob = await ensureBlob(await batchDownload(ids))
    saveBlob(blob, `files-${Date.now()}.zip`)
    ElMessage.success('打包下载已开始')
  } catch (error) {
    ElMessage.error(error?.message || '批量下载失败')
  } finally {
    batchWorking.value = false
  }
}

async function batchDeleteSelected() {
  const ids = selectedFiles.value.map((item) => item.id)
  if (!ids.length) return
  try {
    await ElMessageBox.confirm(`确定将 ${ids.length} 个文件移入回收站？`, '批量删除', { type: 'warning' })
  } catch {
    return
  }
  batchWorking.value = true
  try {
    await batchDelete(ids)
    ElMessage.success(`已删除 ${ids.length} 个文件`)
    await afterBatch()
  } finally {
    batchWorking.value = false
  }
}

async function handleUserCommand(command) {
  if (command === 'logout') {
    await userStore.logout()
    ElMessage.success('已退出登录')
    router.push('/login')
  } else if (command === 'profile') {
    router.push('/profile')
  } else if (command === 'shares') {
    router.push('/shares')
  }
}

/** Element Plus 分页的「每页条数」内部 select 无显式 label，补 aria-label 以满足 axe。 */
function decoratePaginationLabels() {
  document.querySelectorAll('.el-pagination__sizes .el-select__input').forEach((el) => {
    if (!el.getAttribute('aria-label')) {
      el.setAttribute('aria-label', '每页条数')
    }
  })
}

onMounted(async () => {
  if (route.query.recycle === '1') {
    recycleVisible.value = true
  }
  await refreshAll()
  loadTags()
  decoratePaginationLabels()
})

onUpdated(() => decoratePaginationLabels())
</script>

<style scoped>
.home {
  height: 100%;
}

.sidebar {
  display: flex;
  flex-direction: column;
  background: #fff;
  border-right: 1px solid #ebeef5;
}

.logo {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 60px;
  padding: 0 20px;
  font-size: 18px;
  font-weight: 600;
}

.logo-icon {
  font-size: 22px;
}

.menu-block {
  padding: 4px 12px 8px;
}

.menu-item {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 38px;
  padding: 0 12px;
  border-radius: 6px;
  color: #303133;
  cursor: pointer;
}

.menu-item:hover {
  background: #f5f7fa;
}

.menu-item.active {
  background: #ecf5ff;
  color: #409eff;
}

.tree-title {
  padding: 8px 24px 4px;
  font-size: 12px;
  color: #909399;
}

.tree-wrap {
  flex: 1;
  overflow: auto;
  padding: 0 8px;
}

.tree-node {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  width: 100%;
  padding-right: 6px;
}

.tree-label {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow: hidden;
}

.tree-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.more {
  color: #909399;
  cursor: pointer;
  visibility: hidden;
}

.tree-node:hover .more {
  visibility: visible;
}

.tree-empty {
  padding: 12px 16px;
  font-size: 12px;
  color: #c0c4cc;
}

.quota {
  padding: 16px 20px;
  border-top: 1px solid #ebeef5;
}

.quota-title {
  margin-bottom: 8px;
  font-size: 13px;
  color: #606266;
}

.quota-text {
  margin-top: 6px;
  font-size: 12px;
  color: #909399;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  gap: 16px;
}

.header-left {
  overflow: hidden;
}

.crumb {
  cursor: pointer;
}

.crumb:hover {
  color: #409eff;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.search {
  width: 260px;
}

.user {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  color: #303133;
  white-space: nowrap;
}

.main {
  padding: 20px;
  overflow: auto;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.toolbar-tip {
  margin-left: 8px;
  color: #909399;
  font-size: 12px;
}

.search-card {
  margin-bottom: 16px;
}

.search-form {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px 8px;
}

.f-keyword {
  width: 180px;
}

.f-type {
  width: 120px;
}

.f-time {
  width: 360px;
}

.f-size {
  width: 100px;
}

.size-sep {
  margin: 0 6px;
  color: #909399;
}

.f-tag {
  width: 160px;
}

.tag-empty {
  padding: 10px;
  text-align: center;
  font-size: 12px;
  color: #909399;
}

.tag-dot {
  display: inline-block;
  width: 10px;
  height: 10px;
  margin-right: 8px;
  border-radius: 50%;
  vertical-align: middle;
}

.row-tag {
  margin-right: 4px;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.content-card {
  min-height: 420px;
}

.name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.name-cell.clickable {
  cursor: pointer;
}

.folder-icon {
  color: #e6a23c;
}

.file-icon {
  color: #909399;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

/* F1/F5: token-driven shell, keyboard reachable navigation and mobile drawer. */
.home {
  min-height: 100dvh;
  background: var(--cd-color-bg);
  overflow-x: hidden;
}

.home .el-container {
  min-width: 0;
}

.main {
  min-width: 0;
}

.content-card {
  overflow: hidden;
}

.sidebar {
  position: relative;
  z-index: 20;
  transition:
    transform var(--cd-duration-base) var(--cd-ease),
    width var(--cd-duration-base) var(--cd-ease);
}

.sidebar.is-collapsed {
  overflow: hidden;
  border-right: 0;
}

.sidebar-collapse {
  position: absolute;
  top: 18px;
  right: 12px;
  z-index: 2;
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  padding: 0;
  color: var(--cd-color-ink-soft);
  background: transparent;
  border: 0;
  border-radius: var(--cd-radius-sm);
  cursor: pointer;
}

.sidebar-collapse:hover,
.sidebar-collapse:focus-visible {
  color: var(--cd-color-primary);
  background: var(--cd-color-primary-soft);
}

.sidebar-close,
.sidebar-scrim {
  display: none;
}

.menu-trigger {
  display: none;
}

.menu-trigger.is-desktop-expand {
  display: inline-flex;
}

.logo-icon {
  display: inline-grid;
  place-items: center;
  width: 22px;
  height: 22px;
  color: var(--cd-color-primary);
}

.logo-icon svg {
  width: 22px;
  height: 22px;
}

.menu-item {
  width: 100%;
  border: 0;
  background: transparent;
  font: inherit;
  text-align: left;
  appearance: none;
  transition: background var(--cd-duration-fast) var(--cd-ease), color var(--cd-duration-fast) var(--cd-ease);
}

.menu-item:focus-visible {
  outline-offset: -2px;
}

.more {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  padding: 0;
  color: var(--cd-color-ink-muted);
  background: transparent;
  border: 0;
  border-radius: var(--cd-radius-sm);
  cursor: pointer;
}

.more:hover,
.more:focus-visible {
  color: var(--cd-color-primary);
  background: var(--cd-color-primary-soft);
}

.tree-node:focus-within .more {
  visibility: visible;
  opacity: 1;
}

.header-left {
  display: flex;
  align-items: center;
  gap: var(--cd-space-2);
  min-width: 0;
}

.crumb,
.user {
  padding: 0;
  color: inherit;
  font: inherit;
  background: transparent;
  border: 0;
  cursor: pointer;
}

.crumb:hover,
.user:hover {
  color: var(--cd-color-primary);
}

.toolbar {
  flex-wrap: wrap;
}

.toolbar-group {
  display: flex;
  align-items: center;
  gap: var(--cd-space-2);
  flex-wrap: wrap;
}

.toolbar-group + .toolbar-group {
  padding-left: var(--cd-space-3);
  border-left: 1px solid var(--cd-color-border);
}

.content-card {
  border-radius: var(--cd-radius-lg);
}

.search-form {
  gap: var(--cd-space-2);
}

.search-form :deep(.el-form-item) {
  margin-right: 0;
}

@media (max-width: 900px) {
  .sidebar {
    position: fixed;
    inset: 0 auto 0 0;
    z-index: 40;
    width: min(86vw, 304px) !important;
    height: 100dvh;
    transform: translateX(-102%);
    box-shadow: var(--cd-shadow-3);
  }

  .sidebar.is-open {
    transform: translateX(0);
  }

  .sidebar-scrim {
    position: fixed;
    inset: 0;
    z-index: 30;
    display: block;
    width: 100%;
    height: 100%;
    padding: 0;
    background: rgba(23, 32, 29, 0.42);
    border: 0;
    cursor: pointer;
  }

  .sidebar-collapse {
    display: none;
  }

  .sidebar-close {
    position: absolute;
    top: var(--cd-space-3);
    right: var(--cd-space-3);
    z-index: 2;
    display: grid;
    place-items: center;
    width: 34px;
    height: 34px;
    padding: 0;
    color: var(--cd-color-ink-soft);
    background: var(--cd-color-surface);
    border: 1px solid var(--cd-color-border);
    border-radius: var(--cd-radius-sm);
    cursor: pointer;
  }

  .menu-trigger {
    display: inline-flex;
  }

  .header {
    height: 56px;
    padding: 0 var(--cd-space-3);
    gap: var(--cd-space-2);
  }

  .search {
    width: min(220px, 42vw);
  }

  .main {
    padding: var(--cd-space-3);
  }

  .toolbar-tip {
    display: none;
  }

  .more {
    visibility: visible;
    opacity: 1;
  }

  .content-card {
    min-height: 280px;
  }
}

@media (max-width: 600px) {
  .header {
    height: auto;
    padding: var(--cd-space-2) var(--cd-space-3);
    flex-wrap: wrap;
  }

  .header-left {
    flex: 1 1 auto;
    min-width: 0;
  }

  /* 搜索独占一行；用户名回到标题行右侧，避免被右边缘裁切 */
  .header-right {
    display: contents;
  }

  .search {
    order: 2;
    flex: 1 1 100%;
    width: 100%;
    min-width: 0;
  }

  .header-right :deep(.el-dropdown) {
    order: 1;
    flex: 0 0 auto;
  }

  .user {
    max-width: none;
    overflow: visible;
    text-overflow: clip;
    white-space: nowrap;
  }

  .toolbar-group {
    width: 100%;
  }

  .toolbar-group .el-button {
    flex: 1 1 100%;
    margin-left: 0;
  }

  .toolbar-group .el-button + .el-button {
    margin-left: 0;
  }

  .toolbar-group + .toolbar-group {
    padding-left: 0;
    border-left: 0;
  }

  .search-form :deep(.el-form-item) {
    width: 100%;
  }

  .f-keyword,
  .f-type,
  .f-time,
  .f-tag {
    width: 100%;
  }

  .f-size {
    flex: 1;
    width: auto;
  }
}

/* 深色模式：顶栏与侧栏统一深色背景，导航文字提亮为近白色。 */
[data-theme="dark"] .header {
  color: var(--cd-color-ink);
  background: var(--cd-color-surface);
  border-bottom-color: var(--cd-color-border);
}

[data-theme="dark"] .menu-item {
  color: var(--cd-color-ink);
}

[data-theme="dark"] .menu-item:hover {
  background: var(--cd-color-surface-muted);
}

[data-theme="dark"] .menu-item.active {
  color: var(--cd-color-primary);
  background: var(--cd-color-primary-soft);
}

[data-theme="dark"] .logo {
  color: var(--cd-color-ink);
}

[data-theme="dark"] .tree-title,
[data-theme="dark"] .quota-title {
  color: var(--cd-color-ink-soft);
}

[data-theme="dark"] .quota-text {
  color: var(--cd-color-ink-muted);
}
</style>
