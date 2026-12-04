<template>
  <main id="main-content" class="auth-page" tabindex="-1">
    <section class="auth-brand" aria-label="个人云盘产品介绍">
      <div class="brand-mark" aria-hidden="true">
        <svg class="cd-icon-enter" :style="{ '--cd-icon-delay': '0ms' }" viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="2.4">
          <path d="M14 34h21a7 7 0 0 0 .8-13.96A11.5 11.5 0 0 0 14.2 18.5 8 8 0 0 0 14 34Z" />
          <path d="M18 27h12M24 21v12" stroke-linecap="round" />
        </svg>
      </div>
      <p class="cd-eyebrow">PRIVATE CLOUD</p>
      <h1>个人云盘</h1>
      <p class="brand-lead">把文件、版本与分享链接放在一个可控的私有空间里。上传、检索、分享，都不离开你的账号边界。</p>
      <ul class="brand-points">
        <li>分片上传与断点续传</li>
        <li>提取码、有效期与权限控制</li>
        <li>回收站、版本与标签检索</li>
      </ul>
      <p class="brand-foot">个人云盘 · 文件存储与分享</p>
    </section>

    <section class="auth-panel" aria-label="登录与注册">
      <div class="auth-card">
        <header class="auth-head">
          <p class="cd-eyebrow">ACCOUNT</p>
          <h2>{{ activeTab === 'login' ? '欢迎回来' : '创建账号' }}</h2>
          <p class="auth-sub">
            {{ activeTab === 'login' ? '使用用户名和密码进入你的文件空间。' : '注册后即可获得 5GB 初始配额。' }}
          </p>
        </header>

        <el-tabs v-model="activeTab" class="login-tabs" @tab-change="formError = ''">
          <el-tab-pane label="登录" name="login">
            <el-form
              ref="loginFormRef"
              :model="loginForm"
              :rules="loginRules"
              label-position="top"
              @submit.prevent="handleLogin"
            >
              <el-form-item label="用户名" prop="username">
                <AppInput
                  v-model="loginForm.username"
                  autocomplete="username"
                  placeholder="请输入用户名"
                  :prefix-icon="User"
                />
              </el-form-item>
              <el-form-item label="密码" prop="password">
                <AppInput
                  v-model="loginForm.password"
                  type="password"
                  show-password
                  autocomplete="current-password"
                  placeholder="请输入密码"
                  :prefix-icon="Lock"
                />
              </el-form-item>

              <p v-if="formError" class="form-error" role="alert" aria-live="polite">{{ formError }}</p>

              <AppButton type="primary" class="submit-btn" native-type="submit" :loading="loading">
                登录
              </AppButton>
              <p class="hint">登录遇到问题？请联系系统管理员。</p>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="注册" name="register">
            <el-form
              ref="registerFormRef"
              :model="registerForm"
              :rules="registerRules"
              label-position="top"
              @submit.prevent="handleRegister"
            >
              <el-form-item label="用户名" prop="username">
                <AppInput
                  v-model="registerForm.username"
                  autocomplete="username"
                  placeholder="4-20 位字母、数字或下划线"
                  :prefix-icon="User"
                />
              </el-form-item>
              <el-form-item label="昵称" prop="nickname">
                <AppInput
                  v-model="registerForm.nickname"
                  autocomplete="nickname"
                  placeholder="请输入昵称"
                  :prefix-icon="Avatar"
                />
              </el-form-item>
              <el-form-item label="密码" prop="password">
                <AppInput
                  v-model="registerForm.password"
                  type="password"
                  show-password
                  autocomplete="new-password"
                  placeholder="6-32 位，含字母和数字"
                  :prefix-icon="Lock"
                />
              </el-form-item>
              <el-form-item label="确认密码" prop="confirmPassword">
                <AppInput
                  v-model="registerForm.confirmPassword"
                  type="password"
                  show-password
                  autocomplete="new-password"
                  placeholder="请再次输入密码"
                  :prefix-icon="Lock"
                />
              </el-form-item>

              <p v-if="formError" class="form-error" role="alert" aria-live="polite">{{ formError }}</p>

              <AppButton type="primary" class="submit-btn" native-type="submit" :loading="loading">
                注册
              </AppButton>
            </el-form>
          </el-tab-pane>
        </el-tabs>
      </div>
    </section>
  </main>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Avatar } from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'
import { register } from '../api/auth'
import { AppButton, AppInput } from '../components/ui'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const activeTab = ref('login')
const loading = ref(false)
const formError = ref('')
const loginFormRef = ref()
const registerFormRef = ref()

const loginForm = reactive({ username: '', password: '' })
const registerForm = reactive({ username: '', nickname: '', password: '', confirmPassword: '' })

const loginRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{4,20}$/, message: '4-20 位字母、数字或下划线', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { pattern: /^(?=.*[A-Za-z])(?=.*\d)[\S]{6,32}$/, message: '6-32 位，含字母和数字', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== registerForm.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

async function handleLogin() {
  formError.value = ''
  try {
    await loginFormRef.value.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    await userStore.login({ username: loginForm.username, password: loginForm.password })
    ElMessage.success('登录成功')
    router.push(route.query.redirect || '/')
  } catch (error) {
    formError.value = error?.message || '登录失败，请检查用户名和密码'
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  formError.value = ''
  try {
    await registerFormRef.value.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    await register({ username: registerForm.username, nickname: registerForm.nickname, password: registerForm.password })
    ElMessage.success('注册成功，请登录')
    loginForm.username = registerForm.username
    loginForm.password = ''
    activeTab.value = 'login'
  } catch (error) {
    formError.value = error?.message || '注册失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page {
  display: grid;
  grid-template-columns: minmax(0, 1.02fr) minmax(420px, 0.98fr);
  min-height: 100dvh;
  overflow-x: hidden;
  background: var(--cd-color-bg);
}

.auth-brand {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: var(--cd-space-4);
  padding: clamp(40px, 6vw, 88px);
  color: #f8faf8;
  background: var(--cd-color-ink);
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 56px;
  height: 56px;
  color: #9de1d8;
  border: 1px solid rgba(157, 225, 216, 0.38);
  border-radius: var(--cd-radius-lg);
}

.brand-mark svg {
  width: 34px;
  height: 34px;
}

.auth-brand .cd-eyebrow {
  color: #9de1d8;
}

.auth-brand h1 {
  margin: 0;
  font-size: clamp(34px, 4.6vw, 56px);
  font-weight: 650;
  letter-spacing: -0.045em;
}

.brand-lead {
  max-width: 34em;
  margin: 0;
  color: #c7d4ce;
  font-size: 15px;
  line-height: 1.75;
}

.brand-points {
  display: grid;
  gap: var(--cd-space-2);
  margin: var(--cd-space-4) 0 0;
  padding: 0;
  list-style: none;
  color: #dce7e2;
  font-size: 13px;
}

.brand-points li {
  display: flex;
  align-items: center;
  gap: var(--cd-space-2);
}

.brand-points li::before {
  width: 6px;
  height: 6px;
  content: "";
  background: #9de1d8;
  border-radius: 50%;
}

.brand-foot {
  margin: var(--cd-space-6) 0 0;
  color: #8fa19a;
  font-size: 12px;
}

.auth-panel {
  display: grid;
  place-items: center;
  padding: var(--cd-space-6) var(--cd-space-5);
}

.auth-card {
  width: min(440px, 100%);
  max-width: calc(100vw - 32px);
  padding: var(--cd-space-6);
  background: var(--cd-color-surface);
  border: 1px solid var(--cd-color-border);
  border-radius: var(--cd-radius-lg);
  box-shadow: var(--cd-shadow-2);
}

.auth-head h2 {
  margin: var(--cd-space-1) 0 0;
  font-size: 24px;
  font-weight: 650;
  letter-spacing: -0.02em;
}

.auth-sub {
  margin: var(--cd-space-1) 0 0;
  color: var(--cd-color-ink-muted);
  font-size: 13px;
  line-height: 1.6;
}

.login-tabs {
  margin-top: var(--cd-space-4);
}

.login-tabs :deep(.el-tabs__header) {
  margin-bottom: var(--cd-space-4);
}

.submit-btn {
  width: 100%;
  height: 40px;
  margin-top: var(--cd-space-2);
}

.form-error {
  margin: 0 0 var(--cd-space-3);
  padding: var(--cd-space-2) var(--cd-space-3);
  color: var(--cd-color-danger);
  font-size: 12px;
  line-height: 1.5;
  background: var(--cd-color-danger-soft);
  border: 1px solid #f3c7c2;
  border-radius: var(--cd-radius-sm);
}

.hint {
  margin: var(--cd-space-3) 0 0;
  color: var(--cd-color-ink-muted);
  font-size: 12px;
  text-align: center;
}

@media (max-width: 880px) {
  .auth-page {
    width: 100vw;
    max-width: 100vw;
    grid-template-columns: minmax(0, 1fr);
  }

  .auth-panel {
    align-items: start;
    width: 100%;
    min-width: 0;
    padding: var(--cd-space-4);
  }

  .auth-brand {
    gap: var(--cd-space-2);
    padding: var(--cd-space-5);
    border-bottom: 1px solid rgba(255, 255, 255, 0.12);
  }

  .auth-brand h1 {
    font-size: 30px;
  }

  .brand-lead,
  .brand-points,
  .brand-foot {
    display: none;
  }

  .auth-card {
    width: 100%;
    max-width: 100%;
    padding: var(--cd-space-5);
    box-shadow: var(--cd-shadow-1);
  }
}
</style>