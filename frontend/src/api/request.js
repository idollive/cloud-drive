import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: '/api/v1',
  timeout: 30000
})

/** 判断是否为请求取消（axois CanceledError 或手动 abort），取消属于正常控制流，不提示、不更新状态 */
export function isRequestCancelled(error) {
  return (
    axios.isCancel(error) ||
    error?.name === 'CanceledError' ||
    error?.name === 'AbortError' ||
    error?.code === 'ERR_CANCELED'
  )
}

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('cloud_drive_token')
  const isPublicShare = String(config.url || '').startsWith('/s/')
  if (token && !isPublicShare && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code === 'number' && body.code !== 0) {
      // silent: 调用方自行处理错误提示（如公开分享页按错误码定制提示）
      if (!response.config?.silent) {
        ElMessage.error(body.message || '操作失败')
      }
      const error = new Error(body.message || '操作失败')
      error.code = body.code
      error.data = body.data
      return Promise.reject(error)
    }
    return body
  },
  (error) => {
    // TD5：取消的请求静默忽略，不能再弹「网络异常」或跳转登录
    if (isRequestCancelled(error)) {
      return Promise.reject(error)
    }
    if (!error.config?.silent) {
      const status = error.response?.status
      if (status === 401) {
        localStorage.removeItem('cloud_drive_token')
        localStorage.removeItem('cloud_drive_user')
        if (window.location.pathname !== '/login') {
          const redirect = encodeURIComponent(window.location.pathname + window.location.search)
          window.location.href = `/login?redirect=${redirect}`
        }
      } else {
        ElMessage.error(error.response?.data?.message || '网络异常，请稍后重试')
      }
    }
    return Promise.reject(error)
  }
)

export default request
