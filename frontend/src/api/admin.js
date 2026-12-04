import request from './request'

export function listAdminUsers(params) {
  return request.get('/admin/users', { params })
}

export function updateUserStatus(id, status) {
  return request.put('/admin/users/' + id + '/status', { status })
}

export function updateUserQuota(id, quotaBytes) {
  return request.put('/admin/users/' + id + '/quota', { quotaBytes })
}

export function resetUserPassword(id, newPassword) {
  return request.put('/admin/users/' + id + '/password', { newPassword })
}

export function listAdminShares(params) {
  return request.get('/admin/shares', { params })
}

export function cancelAdminShare(id) {
  return request.delete('/admin/shares/' + id)
}

export function listAdminLogs(params) {
  return request.get('/admin/logs', { params })
}

export function getAdminStats() {
  return request.get('/admin/stats')
}

/** 数据可视化聚合（docs/15）。 */
export function getAdminDashboard() {
  return request.get('/admin/dashboard')
}

/** 全站文件下钻。 */
export function searchAdminFiles(params) {
  return request.get('/admin/files', { params })
}

export function listAdminConfigs() {
  return request.get('/admin/configs')
}

/** 批量更新配置：[{ configKey, configValue }] */
export function updateAdminConfigs(data) {
  return request.put('/admin/configs', data)
}
