import request from './request'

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

/** 公开：分享元数据 */
export function getSharePublic(code, config = {}) {
  return request.get('/s/' + encodeURIComponent(code), config)
}

/** 公开：校验提取码，返回访问票据 */
export function verifyExtractCode(code, data, config = {}) {
  return request.post('/s/' + encodeURIComponent(code) + '/verify', data, config)
}

/** 公开：文件夹分享下一层条目 */
export function getShareItems(code, params, config = {}) {
  return request.get('/s/' + encodeURIComponent(code) + '/items', { params, ...config })
}

/** 公开：上传投递（仅 UPLOAD 权限，multipart 字段名 file） */
export function uploadToShare(code, formData, options = {}) {
  const { accessToken, ...config } = options
  return request.post('/s/' + encodeURIComponent(code) + '/upload', formData, {
    timeout: 0,
    params: accessToken ? { accessToken } : undefined,
    ...config
  })
}

/**
 * 拼接公开访问地址（浏览器直接打开，302 到签名 URL）。
 * 使用 request 实例的 baseURL，避免硬编码 API 前缀。
 */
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
