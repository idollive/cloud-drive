import request from './request'

export function listVersions(fileId) {
  return request.get('/files/' + fileId + '/versions')
}

export function rollbackVersion(fileId, versionNo) {
  return request.post('/files/' + fileId + '/versions/' + versionNo + '/rollback')
}

export function deleteVersion(fileId, versionNo) {
  return request.delete('/files/' + fileId + '/versions/' + versionNo)
}

/**
 * 下载指定版本：后端返回 302 到 S3 签名 URL，浏览器 XHR 自动跟随；
 * S3（SeaweedFS）对 GET 返回 CORS 头，因此能拿到二进制内容再落盘。
 * 若后端在重定向前返回业务错误（JSON），responseType=blob 会把错误体包成 Blob，这里解出来抛错。
 */
export async function fetchVersionBlob(fileId, versionNo) {
  const data = await request.get('/files/' + fileId + '/versions/' + versionNo + '/download', {
    responseType: 'blob'
  })
  if (typeof Blob !== 'undefined' && data instanceof Blob && (data.type || '').includes('application/json')) {
    const text = await data.text()
    let message = '下载失败'
    try {
      const body = JSON.parse(text)
      message = body?.message || message
    } catch {
      // 非 JSON 错误体，使用默认提示
    }
    throw new Error(message)
  }
  return data
}
