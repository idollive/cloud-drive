<template>
  <div class="profile-page">
    <AppPageHeader title="个人资料" subtitle="查看账号信息，修改昵称、邮箱、头像与登录密码">
      <template #back>
        <el-button text :icon="ArrowLeft" @click="router.push('/')">返回我的文件</el-button>
      </template>
    </AppPageHeader>

    <main id="main-content" class="profile-body" tabindex="-1">
      <AppErrorState v-if="loadError" :message="loadError" @retry="loadProfile" />
      <div v-else v-loading="loading" class="profile-grid">
        <section class="panel">
          <header class="panel-head">
            <h2>基本信息</h2>
            <p>用户名与角色由系统维护，不可修改。</p>
          </header>

          <el-form
            ref="profileFormRef"
            :model="profileForm"
            :rules="profileRules"
            label-position="top"
            @submit.prevent="saveProfile"
          >
            <div class="identity-row">
              <el-avatar v-if="profileForm.avatar" :size="52" :src="profileForm.avatar" />
              <el-avatar v-else :size="52">{{ avatarText }}</el-avatar>
              <div class="identity-copy">
                <p class="identity-name">{{ userStore.userInfo?.username || '-' }}</p>
                <div class="identity-meta">
                  <el-tag size="small" effect="plain">{{ roleText }}</el-tag>
                  <span v-if="quotaText" class="muted">{{ quotaText }}</span>
                </div>
              </div>
            </div>

            <el-form-item label="用户名">
              <el-input :model-value="userStore.userInfo?.username || ''" disabled />
            </el-form-item>
            <el-form-item label="昵称" prop="nickname">
              <el-input v-model="profileForm.nickname" maxlength="20" show-word-limit placeholder="请输入昵称" />
            </el-form-item>
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="profileForm.email" maxlength="100" placeholder="name@example.com" />
            </el-form-item>
            <el-form-item label="头像地址" prop="avatar">
              <el-input v-model="profileForm.avatar" maxlength="255" placeholder="https://example.com/avatar.png" />
            </el-form-item>

            <div class="form-actions">
              <AppButton type="primary" native-type="submit" :loading="profileSaving">保存资料</AppButton>
              <el-button :disabled="profileSaving" @click="resetProfile">重置</el-button>
            </div>
          </el-form>
        </section>

        <section class="panel">
          <header class="panel-head">
            <h2>修改密码</h2>
            <p>修改成功后当前登录凭证立即失效，请使用新密码重新登录。</p>
          </header>

          <el-form
            ref="passwordFormRef"
            :model="passwordForm"
            :rules="passwordRules"
            label-position="top"
            @submit.prevent="submitPassword"
          >
            <el-form-item label="原密码" prop="oldPassword">
              <el-input v-model="passwordForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
            </el-form-item>
            <el-form-item label="新密码" prop="newPassword">
              <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="6-32 位，需包含字母和数字" />
            </el-form-item>
            <el-form-item label="确认新密码" prop="confirmPassword">
              <el-input v-model="passwordForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
            </el-form-item>

            <div class="form-actions">
              <AppButton type="primary" native-type="submit" :loading="passwordSaving">修改密码</AppButton>
              <el-button :disabled="passwordSaving" @click="resetPassword">清空</el-button>
            </div>
          </el-form>
        </section>
      </div>
    </main>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import { changePassword, updateProfile } from '../api/auth'
import { useUserStore } from '../stores/user'
import { formatSize } from '../utils/format'
import { AppButton, AppErrorState, AppPageHeader } from '../components/ui'

const router = useRouter()
const userStore = useUserStore()

const loading = ref(true)
const loadError = ref('')
const profileSaving = ref(false)
const passwordSaving = ref(false)

const profileFormRef = ref(null)
const passwordFormRef = ref(null)

const profileForm = reactive({
  nickname: '',
  email: '',
  avatar: ''
})

const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const avatarText = computed(() => {
  const name = userStore.userInfo?.nickname || userStore.userInfo?.username || '用户'
  return String(name).slice(0, 1).toUpperCase()
})

const roleText = computed(() => (userStore.userInfo?.role === 'ADMIN' ? '管理员' : '普通用户'))

const quotaText = computed(() => {
  const user = userStore.userInfo
  if (!user) return ''
  const used = formatSize(user.usedBytes || 0)
  const total = user.quotaBytes > 0 ? formatSize(user.quotaBytes) : '不限'
  return `已用 ${used} / ${total}`
})

const profileRules = {
  nickname: [{ max: 20, message: '昵称不能超过 20 个字符', trigger: 'blur' }],
  email: [
    { type: 'email', message: '邮箱格式不正确', trigger: ['blur', 'change'] },
    { max: 100, message: '邮箱过长', trigger: 'blur' }
  ],
  avatar: [{ max: 255, message: '头像地址过长', trigger: 'blur' }]
}

const passwordRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    {
      pattern: /^(?=.*[A-Za-z])(?=.*\d)\S{6,32}$/,
      message: '密码需为 6-32 位且同时包含字母和数字',
      trigger: 'blur'
    }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== passwordForm.newPassword) callback(new Error('两次输入的新密码不一致'))
        else callback()
      },
      trigger: ['blur', 'change']
    }
  ]
}

function fillProfile() {
  const user = userStore.userInfo || {}
  profileForm.nickname = user.nickname || ''
  profileForm.email = user.email || ''
  profileForm.avatar = user.avatar || ''
}

async function loadProfile() {
  loading.value = true
  loadError.value = ''
  try {
    await userStore.fetchMe()
    fillProfile()
  } catch (error) {
    loadError.value = error?.message || '个人资料加载失败'
  } finally {
    loading.value = false
  }
}

function resetProfile() {
  fillProfile()
  profileFormRef.value?.clearValidate()
}

async function saveProfile() {
  const valid = await profileFormRef.value?.validate().catch(() => false)
  if (!valid) return
  profileSaving.value = true
  try {
    const res = await updateProfile({
      nickname: profileForm.nickname,
      email: profileForm.email,
      avatar: profileForm.avatar
    })
    userStore.setUserInfo(res.data)
    fillProfile()
    ElMessage.success('个人资料已保存')
  } finally {
    profileSaving.value = false
  }
}

function resetPassword() {
  passwordForm.oldPassword = ''
  passwordForm.newPassword = ''
  passwordForm.confirmPassword = ''
  passwordFormRef.value?.clearValidate()
}

async function submitPassword() {
  const valid = await passwordFormRef.value?.validate().catch(() => false)
  if (!valid) return
  try {
    await ElMessageBox.confirm(
      '修改密码后当前登录状态会立即失效，需要使用新密码重新登录。确定继续？',
      '修改密码',
      { type: 'warning' }
    )
  } catch {
    return
  }
  passwordSaving.value = true
  try {
    await changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    ElMessage.success('密码已修改，请使用新密码重新登录')
    localStorage.removeItem('cloud_drive_token')
    localStorage.removeItem('cloud_drive_user')
    userStore.token = ''
    userStore.userInfo = null
    router.replace('/login')
  } finally {
    passwordSaving.value = false
  }
}

onMounted(() => {
  fillProfile()
  loadProfile()
})
</script>

<style scoped>
.profile-page {
  min-height: 100%;
  background: var(--cd-color-bg);
}

.profile-body {
  max-width: 1080px;
  margin: 0 auto;
  padding: var(--cd-space-5);
}

.profile-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 0.85fr);
  gap: var(--cd-space-5);
  align-items: start;
}

.panel {
  padding: var(--cd-space-5);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-lg);
  box-shadow: var(--cd-shadow-1);
}

.panel-head {
  margin-bottom: var(--cd-space-4);
}

.panel-head h2 {
  margin: 0;
  font-size: 17px;
  font-weight: 600;
  color: var(--cd-color-ink);
}

.panel-head p {
  margin: 4px 0 0;
  color: var(--cd-color-ink-muted);
  font-size: 13px;
}

.identity-row {
  display: flex;
  align-items: center;
  gap: var(--cd-space-3);
  margin-bottom: var(--cd-space-4);
  padding-bottom: var(--cd-space-4);
  border-bottom: 1px solid var(--cd-color-border);
}

.identity-copy {
  min-width: 0;
}

.identity-name {
  margin: 0 0 4px;
  font-size: 16px;
  font-weight: 600;
  color: var(--cd-color-ink);
}

.identity-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--cd-space-2);
}

.muted {
  color: var(--cd-color-ink-muted);
  font-size: 12px;
}

.form-actions {
  display: flex;
  gap: var(--cd-space-2);
  margin-top: var(--cd-space-2);
}

@media (max-width: 820px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }

  .profile-body {
    padding: var(--cd-space-4);
  }
}
</style>
