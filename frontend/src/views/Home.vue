<template>
  <el-container class="home">
    <el-aside width="220px" class="sidebar">
      <div class="logo">
        <span class="logo-icon">☁</span>
        <span>个人云盘</span>
      </div>
      <el-menu :default-active="activeMenu" class="menu">
        <el-menu-item index="files">我的文件</el-menu-item>
        <el-menu-item index="shares">我的分享</el-menu-item>
        <el-menu-item index="recycle">回收站</el-menu-item>
        <el-menu-item index="tags">标签</el-menu-item>
      </el-menu>
      <div class="quota">
        <div class="quota-title">存储空间</div>
        <el-progress :percentage="quotaPercent" :stroke-width="8" :show-text="false" />
        <div class="quota-text">{{ formatSize(usedBytes) }} / {{ formatSize(quotaBytes) }}</div>
      </div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-input v-model="keyword" placeholder="搜索文件名 / 标签" class="search" disabled />
        </div>
        <div class="header-right">
          <el-tag :type="healthOk ? 'success' : 'danger'" effect="plain">
            后端 {{ healthOk ? '已连接' : '未连接' }}
          </el-tag>
          <el-dropdown @command="handleCommand">
            <span class="user">
              {{ userStore.userInfo?.nickname || '用户' }}
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人信息</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="main">
        <div class="toolbar">
          <el-button type="primary" disabled>上传文件</el-button>
          <el-button disabled>新建文件夹</el-button>
          <span class="toolbar-tip">文件管理功能将在 M3 阶段实现</span>
        </div>

        <el-card shadow="never" class="content-card">
          <el-empty description="暂无文件，文件列表模块开发中" />
        </el-card>

        <el-card shadow="never" class="info-card">
          <template #header>环境自检</template>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="后端服务">http://127.0.0.1:8080/api/v1</el-descriptions-item>
            <el-descriptions-item label="健康检查">{{ healthText }}</el-descriptions-item>
            <el-descriptions-item label="前端端口">5173（dev，生产 80）</el-descriptions-item>
            <el-descriptions-item label="接口文档">http://localhost:8080/doc.html</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowDown } from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'
import { getHealth } from '../api/auth'

const router = useRouter()
const userStore = useUserStore()

const activeMenu = ref('files')
const keyword = ref('')
const healthOk = ref(false)
const healthText = ref('检测中…')
const quotaBytes = ref(5 * 1024 * 1024 * 1024)
const usedBytes = ref(0)

const quotaPercent = computed(() => Math.min(100, Math.round((usedBytes.value / quotaBytes.value) * 100)))

function formatSize(bytes) {
  if (!bytes) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let index = 0
  let value = bytes
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index += 1
  }
  return `${value.toFixed(index === 0 ? 0 : 1)} ${units[index]}`
}

async function checkHealth() {
  try {
    const res = await getHealth()
    healthOk.value = res.data?.status === 'UP'
    healthText.value = healthOk.value ? `UP（${res.data?.version}）` : 'DOWN'
  } catch {
    healthOk.value = false
    healthText.value = '连接失败'
  }
}

async function handleCommand(command) {
  if (command === 'logout') {
    await userStore.logout()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}

onMounted(async () => {
  checkHealth()
  if (userStore.isLoggedIn) {
    try {
      await userStore.fetchMe()
    } catch {
      // 后端未启动时忽略，不阻塞页面
    }
  }
})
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

.menu {
  flex: 1;
  border-right: none;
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
}

.search {
  width: 320px;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.user {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  color: #303133;
}

.main {
  padding: 20px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.toolbar-tip {
  color: #909399;
  font-size: 12px;
}

.content-card {
  margin-bottom: 16px;
}
</style>
