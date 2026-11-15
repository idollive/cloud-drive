import request from './request'

export function listFiles(params) {
  return request.get('/files', { params })
}

export function getFile(id) {
  return request.get('/files/' + id)
}

export function renameFile(id, name) {
  return request.put('/files/' + id + '/rename', { name })
}

export function moveFile(id, folderId) {
  return request.put('/files/' + id + '/move', { folderId })
}

export function deleteFile(id) {
  return request.delete('/files/' + id)
}

export function getDownloadUrl(id) {
  return request.get('/files/' + id + '/download/url')
}

export function uploadCheck(data) {
  return request.post('/files/upload/check', data)
}

export function uploadInit(data) {
  return request.post('/files/upload/init', data)
}

export function uploadStatus(uploadId) {
  return request.get('/files/upload/' + uploadId)
}

export function uploadChunk(formData, onUploadProgress) {
  return request.post('/files/upload/chunk', formData, {
    timeout: 0,
    onUploadProgress
  })
}

export function mergeUpload(uploadId) {
  return request.post('/files/upload/merge', { uploadId }, { timeout: 0 })
}
