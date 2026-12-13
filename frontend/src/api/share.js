import request from './request'

function ticketHeaders(accessToken, json = false) {
  const headers = {}
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`
  if (json) headers.Accept = 'application/json'
  return headers
}

/** 创建分享（需登录） */
export function createShare(data) {
  return request.post('/shares', data)
}

/** 我的分享（分页） */
export function listShares(params) {
  return request.get('/shares', { params })
}

/** 分享详情（含最近访问日志） */
export function getShareDetail(id) {
  return request.get('/shares/' + id)
}

/** 取消分享 */
export function cancelShare(id) {
  return request.delete('/shares/' + id)
}

/** 删除已过期/已取消的分享（移入回收站） */
export function deleteShare(id) {
  return request.delete('/shares/' + id + '/recycle')
}

/** 公开：分享元数据；有票据时通过 Header 获取完整信息 */
export function getSharePublic(code, accessToken, config = {}) {
  return request.get('/s/' + encodeURIComponent(code), {
    ...config,
    headers: { ...ticketHeaders(accessToken), ...(config.headers || {}) }
  })
}

/** 公开：校验提取码，返回访问票据 */
export function verifyExtractCode(code, data, config = {}) {
  return request.post('/s/' + encodeURIComponent(code) + '/verify', data, config)
}

/** 公开：文件夹分享下一层条目 */
export function getShareItems(code, accessToken, config = {}) {
  return request.get('/s/' + encodeURIComponent(code) + '/items', {
    ...config,
    headers: { ...ticketHeaders(accessToken), ...(config.headers || {}) }
  })
}

/** 公开：上传投递（仅 UPLOAD 权限，multipart 字段名 file） */
export function uploadToShare(code, formData, options = {}) {
  const { accessToken, ...config } = options
  return request.post('/s/' + encodeURIComponent(code) + '/upload', formData, {
    timeout: 0,
    ...config,
    headers: { ...ticketHeaders(accessToken), ...(config.headers || {}) }
  })
}

/** Header 验票并取得短时签名 URL，避免 accessToken 进入浏览器历史与日志。 */
export async function resolveShareAccessUrl(code, action, { accessToken, fileId } = {}, config = {}) {
  const params = {}
  if (fileId !== undefined && fileId !== null) params.fileId = fileId
  const res = await request.get('/s/' + encodeURIComponent(code) + '/' + action, {
    ...config,
    params,
    headers: { ...ticketHeaders(accessToken, true), ...(config.headers || {}) }
  })
  return res.data?.url
}

/** 旧版 query 地址保留一个版本兼容；新前端不再使用。 */
export function buildShareAccessUrl(code, action, { accessToken, fileId } = {}) {
  const params = {}
  if (accessToken) params.accessToken = accessToken
  if (fileId !== undefined && fileId !== null) params.fileId = fileId
  return request.getUri({
    url: '/s/' + encodeURIComponent(code) + '/' + action,
    params: Object.keys(params).length ? params : undefined
  })
}

/** 原始分享链接（生产环境走 app.share.publicBaseUrl，开发态用当前站点） */
export function buildShareLink(code) {
  return window.location.origin + '/s/' + encodeURIComponent(code)
}

/** H1：公开文件夹分享打包下载（返回 Blob，携带分享票据 Header） */
export function downloadShareZip(code, accessToken) {
  return request.get('/s/' + encodeURIComponent(code) + '/download/zip', {
    responseType: 'blob',
    timeout: 0,
    headers: ticketHeaders(accessToken)
  })
}
