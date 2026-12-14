import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { login as loginApi, logout as logoutApi, getMe } from '../api/auth'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('cloud_drive_token') || '')
  const userInfo = ref(loadStoredUser())

  function loadStoredUser() {
    try {
      return JSON.parse(localStorage.getItem('cloud_drive_user') || 'null')
    } catch {
      localStorage.removeItem('cloud_drive_user')
      return null
    }
  }

  const isLoggedIn = computed(() => !!token.value)

  async function login(form) {
    const res = await loginApi(form)
    token.value = res.data.token
    userInfo.value = res.data.user
    localStorage.setItem('cloud_drive_token', token.value)
    localStorage.setItem('cloud_drive_user', JSON.stringify(userInfo.value))
  }

  async function fetchMe() {
    const res = await getMe()
    userInfo.value = res.data
    localStorage.setItem('cloud_drive_user', JSON.stringify(userInfo.value))
  }

  function setUserInfo(user) {
    userInfo.value = user
    localStorage.setItem('cloud_drive_user', JSON.stringify(user))
  }

  async function logout() {
    try {
      await logoutApi()
    } finally {
      token.value = ''
      userInfo.value = null
      localStorage.removeItem('cloud_drive_token')
      localStorage.removeItem('cloud_drive_user')
    }
  }

  return { token, userInfo, isLoggedIn, login, fetchMe, setUserInfo, logout }
})
