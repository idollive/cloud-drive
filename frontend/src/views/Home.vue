<template>
  <el-container class="home">
    <el-aside width="250px" class="sidebar">
      <div class="logo">
        <span class="logo-icon">☁</span>
        <span>个人云盘</span>
      </div>

      <div class="menu-block">
        <div class="menu-item" :class="{ active: currentFolderId === 0 }" @click="goFolder(0)">
          <el-icon><HomeFilled /></el-icon>
          <span>我的文件</span>
        </div>
        <div class="menu-item" @click="recycleVisible = true">
          <el-icon><Delete /></el-icon>
          <span>回收站</span>
        </div>
      </div>

      <div class="tree-title">文件夹</div>
      <div class="tree-wrap">
        <el-tree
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
                <el-icon class="more" @click.stop><MoreFilled /></el-icon>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="rename">重命名</el-dropdown-item>
                    <el-dropdown-item command="move">移动</el-dropdown-item>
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
        <el-progress :percentage="quotaPercent" :stroke-width="8" :show-text="false" />
        <div class="quota-text">{{ formatSize(usedBytes) }} / {{ formatSize(quotaBytes) }}</div>
      </div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-breadcrumb separator="/">
            <el-breadcrumb-item v-for="crumb in breadcrumb" :key="crumb.id">
              <span class="crumb" @click="goFolder(crumb.id)">{{ crumb.name }}</span>
            </el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <el-input
            v-model="keyword"
            placeholder="搜索当前目录的文件名"
            class="search"
            clearable
            @keyup.enter="search"
            @clear="search"
          >
            <template #prefix>
              <el-icon><Search /></el-icon>
            </template>
          </el-input>
          <el-dropdown @command="handleUserCommand">
            <span class="user">
              {{ userStore.userInfo?.nickname || '用户' }}
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="main">
        <div class="toolbar">
          <el-button type="primary" @click="uploadVisible = true">
            <el-icon><Upload /></el-icon>
            <span>上传文件</span>
          </el-button>
          <el-button @click="createFolderDialog">
            <el-icon><Plus /></el-icon>
            <span>新建文件夹</span>
          </el-button>
          <el-button text @click="refreshAll">
            <el-icon><Refresh /></el-icon>
          </el-button>
          <span class="toolbar-tip">支持秒传、断点续传、回收站</span>
        </div>

        <el-card shadow="never" class="content-card">
          <el-table
            v-loading="loading"
            :data="rows"
            row-key="key"
            @sort-change="handleSort"
            @row-dblclick="handleRowDblclick"
          >
            <el-table-column label="名称" prop="name" min-width="260" sortable="custom">
              <template #default="{ row }">
                <span class="name-cell" :class="{ clickable: row.type === 'folder' }" @click="handleRowDblclick(row)">
                  <el-icon :class="row.type === 'folder' ? 'folder-icon' : 'file-icon'">
                    <Folder v-if="row.type === 'folder'" />
                    <Document v-else />
                  </el-icon>
                  <span>{{ row.name }}</span>
                </span>
              </template>
            </el-table-column>
            <el-table-column label="大小" prop="size" width="110" sortable="custom">
              <template #default="{ row }">{{ row.type === 'folder' ? '-' : formatSize(row.size) }}</template>
            </el-table-column>
            <el-table-column label="修改时间" prop="updateTime" width="180" sortable="custom">
              <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="260" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.type === 'file'" link type="primary" @click="download(row)">下载</el-button>
                <el-button link type="primary" @click="renameRow(row)">重命名</el-button>
                <el-button link type="primary" @click="moveRow(row)">移动</el-button>
                <el-button link type="danger" @click="deleteRow(row)">删除</el-button>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty :description="keyword ? '没有匹配的文件' : '此目录暂无内容'" />
            </template>
          </el-table>

          <div class="pager">
            <el-pagination
              v-model:current-page="page"
              v-model:page-size="size"
              :total="total"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next"
              @current-change="loadFiles"
              @size-change="handleSizeChange"
            />
          </div>
        </el-card>
      </el-main>
    </el-container>

    <UploadDialog v-model="uploadVisible" :folder-id="currentFolderId" @success="refreshAll" />
    <MoveDialog
      v-model="moveVisible"
      :type="moveTarget.type"
      :item="moveTarget.item"
      @success="refreshAll"
    />
    <RecycleDrawer v-model="recycleVisible" @success="refreshAll" />
  </el-container>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown,
  Delete,
  Document,
  Folder,
  HomeFilled,
  MoreFilled,
  Plus,
  Refresh,
  Search,
  Upload
} from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'
import { getBreadcrumb, createFolder, deleteFolder, getFolderTree, renameFolder } from '../api/folder'
import { deleteFile, getDownloadUrl, listFiles, renameFile } from '../api/file'
import { formatSize, formatTime } from '../utils/format'
import UploadDialog from '../components/UploadDialog.vue'
import MoveDialog from '../components/MoveDialog.vue'
import RecycleDrawer from '../components/RecycleDrawer.vue'

const router = useRouter()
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

const uploadVisible = ref(false)
const recycleVisible = ref(false)
const moveVisible = ref(false)
const moveTarget = ref({ type: 'file', item: null })

const quotaBytes = computed(() => userStore.userInfo?.quotaBytes || 0)
const usedBytes = computed(() => userStore.userInfo?.usedBytes || 0)
const quotaPercent = computed(() =>
  quotaBytes.value ? Math.min(100, Math.round((usedBytes.value / quotaBytes.value) * 100)) : 0
)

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
    sha256: file.sha256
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
  loading.value = true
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
  } finally {
    loading.value = false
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
  await Promise.all([loadTree(), loadBreadcrumb(), loadFiles(), syncUser()])
}

function goFolder(id) {
  currentFolderId.value = id
  page.value = 1
  keyword.value = ''
  loadBreadcrumb()
  loadFiles()
}

function search() {
  page.value = 1
  loadFiles()
}

function handleSizeChange() {
  page.value = 1
  loadFiles()
}

function handleSort({ prop, order: sortOrder }) {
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

function moveRow(row) {
  moveTarget.value = { type: row.type, item: { id: row.id, name: row.name } }
  moveVisible.value = true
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

async function handleFolderCommand(command, data) {
  if (command === 'rename') {
    await renameRow({ type: 'folder', id: data.id, name: data.name })
  } else if (command === 'move') {
    moveTarget.value = { type: 'folder', item: { id: data.id, name: data.name } }
    moveVisible.value = true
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

async function handleUserCommand(command) {
  if (command === 'logout') {
    await userStore.logout()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}

onMounted(refreshAll)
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
  width: 280px;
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
</style>
