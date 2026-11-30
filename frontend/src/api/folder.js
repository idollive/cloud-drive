import request from './request'

export function getFolderTree() {
  return request.get('/folders/tree')
}

export function getBreadcrumb(folderId) {
  return request.get('/folders/' + folderId + '/breadcrumb')
}

export function createFolder(data) {
  return request.post('/folders', data)
}

export function renameFolder(id, name) {
  return request.put('/folders/' + id + '/rename', { name })
}

export function moveFolder(id, parentId) {
  return request.put('/folders/' + id + '/move', { parentId })
}

export function deleteFolder(id) {
  return request.delete('/folders/' + id)
}

/** H1：文件夹打包下载（返回 Blob） */
export function downloadFolderZip(id) {
  return request.get('/folders/' + id + '/download/zip', { responseType: 'blob', timeout: 0 })
}
