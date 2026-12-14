import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/Login.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    name: 'Home',
    component: () => import('../views/Home.vue')
  },
  {
    path: '/edit/:id',
    name: 'MarkdownEdit',
    component: () => import('../views/MarkdownEdit.vue')
  },
  {
    path: '/shares',
    name: 'MyShares',
    component: () => import('../views/MyShares.vue')
  },
  {
    path: '/space',
    name: 'SpaceOverview',
    component: () => import('../views/SpaceOverview.vue')
  },
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('../views/Profile.vue')
  },
  {
    path: '/admin',
    name: 'Admin',
    component: () => import('../views/Admin.vue'),
    meta: { requiresAdmin: true }
  },
  {
    // 公开分享页：无需登录，不能被鉴权守卫拦截
    path: '/s/:code',
    name: 'SharePublic',
    component: () => import('../views/SharePublic.vue'),
    meta: { public: true }
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  // 切换界面时回到顶部，避免沿用上一页滚动位置造成突兀跳动；
  // 浏览器前进/后退时恢复历史位置，保证连贯。
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    return { top: 0 }
  }
})

function storedUser() {
  try {
    return JSON.parse(localStorage.getItem('cloud_drive_user') || 'null')
  } catch {
    return null
  }
}

router.beforeEach((to) => {
  const token = localStorage.getItem('cloud_drive_token')
  if (!to.meta.public && !token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && token) {
    return { path: '/' }
  }
  if (to.meta.requiresAdmin && storedUser()?.role !== 'ADMIN') {
    return { path: '/' }
  }
  return true
})

// 首屏稳定后空闲预热其余页面模块：fetch/解析与退出动画错峰，
// 避免第一次切换时集中做脚本解析 + 挂载而产生长任务卡顿。
if (typeof window !== 'undefined') {
  router.isReady().then(() => {
    const warm = () => {
      const tasks = [import('../views/MyShares.vue'), import('../views/SpaceOverview.vue'), import('../views/Profile.vue')]
      // 仅管理员预热后台包，普通用户不下载无用 chunk。
      if (storedUser()?.role === 'ADMIN') tasks.push(import('../views/Admin.vue'))
      Promise.all(tasks).catch(() => {})
    }
    if ('requestIdleCallback' in window) {
      window.requestIdleCallback(warm, { timeout: 2500 })
    } else {
      window.setTimeout(warm, 800)
    }
  })
}

export default router
