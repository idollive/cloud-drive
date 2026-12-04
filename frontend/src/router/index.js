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
  routes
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

export default router
