import request from './request'

export function listFiles(params) {
  return request.get('/files', { params })
}

/** 在线创建文本文件（md/txt/csv）：内容直接写入并生成初始版本，返回新文件 */
export function createFile(data) {
  return request.post('/files', data)
}

export function getFile(id, config = {}) {
  return request.get('/files/' + id, config)
}

export function renameFile(id, name) {
  return request.put('/files/' + id + '/rename', { name })
}

export function moveFile(id, folderId) {
  return request.put('/files/' + id + '/move', { folderId })
}

export function copyFile(id, folderId) {
  return request.post('/files/' + id + '/copy', { folderId })
}

export function deleteFile(id) {
  return request.delete('/files/' + id)
}

export function getDownloadUrl(id) {
  return request.get('/files/' + id + '/download/url')
}

/** H3：inline 预览签名 URL（图片/PDF/视频/音频/文本） */
export function getPreviewUrl(id) {
  return request.get('/files/' + id + '/preview/url')
}

/** 同源读取文件原始内容（供 Markdown / Word / 纯文本前端渲染） */
export function getPreviewContent(id, config = {}) {
  return request.get('/files/' + id + '/preview/content', {
    responseType: 'arraybuffer',
    timeout: 0,
    ...config
  })
}

/** 保存在线编辑内容（Markdown），生成新版本 */
export function saveFileContent(id, data) {
  return request.put('/files/' + id + '/content', data)
}

/** 打开编辑会话：获取编辑锁、基准版本与可恢复草稿 */
export function openEditSession(id) {
  return request.post('/files/' + id + '/edit/open')
}

/** 续租编辑锁 */
export function renewEditLock(id, lockToken) {
  return request.post('/files/' + id + '/edit/renew', { lockToken })
}

/** 关闭编辑会话并释放编辑锁 */
export function closeEditSession(id, lockToken) {
  return request.post('/files/' + id + '/edit/close', { lockToken })
}

/** 自动保存草稿（不生成版本） */
export function saveEditDraft(id, data) {
  return request.put('/files/' + id + '/edit/draft', data)
}

/** 删除编辑草稿（忽略草稿） */
export function deleteEditDraft(id) {
  return request.delete('/files/' + id + '/edit/draft')
}

/** H2：批量删除（入回收站） */
export function batchDelete(fileIds) {
  return request.post('/files/batch/delete', { fileIds })
}

/** H2：批量移动 */
export function batchMove(fileIds, folderId) {
  return request.put('/files/batch/move', { fileIds, folderId })
}

/** H2：批量下载 ZIP（返回 Blob） */
export function batchDownload(fileIds) {
  return request.post('/files/batch/download', { fileIds }, { responseType: 'blob', timeout: 0 })
}

/** config 可传 { signal }，用于 TD5 上传取消 */
export function uploadCheck(data, config = {}) {
  return request.post('/files/upload/check', data, config)
}

export function uploadInit(data, config = {}) {
  return request.post('/files/upload/init', data, config)
}

export function uploadStatus(uploadId, config = {}) {
  return request.get('/files/upload/' + uploadId, config)
}

export function uploadChunk(formData, onUploadProgress, config = {}) {
  return request.post('/files/upload/chunk', formData, {
    timeout: 0,
    onUploadProgress,
    ...config
  })
}

/**
 * 合并分片。fileId 可选：传入表示覆盖上传（生成新版本），需与 init 时 fileId 一致。
 */
export function mergeUpload(uploadId, fileId = null, config = {}) {
  const body = { uploadId }
  if (fileId !== null && fileId !== undefined && fileId !== '') {
    body.fileId = fileId
  }
  return request.post('/files/upload/merge', body, { timeout: 0, ...config })
}
