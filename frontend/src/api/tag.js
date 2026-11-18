import request from './request'

export function listTags() {
  return request.get('/tags')
}

export function createTag(data) {
  return request.post('/tags', data)
}

export function updateTag(id, data) {
  return request.put('/tags/' + id, data)
}

export function deleteTag(id) {
  return request.delete('/tags/' + id)
}

/** 设置文件标签：{ tagIds: [...] } */
export function setFileTags(fileId, data) {
  return request.put('/files/' + fileId + '/tags', data)
}
