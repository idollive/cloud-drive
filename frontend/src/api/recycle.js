import request from './request'

export function listRecycle(params) {
  return request.get('/recycle', { params })
}

export function restoreRecycle(data) {
  return request.post('/recycle/restore', data)
}

export function purgeRecycle(data) {
  return request.delete('/recycle', { data })
}

export function emptyRecycle() {
  return request.delete('/recycle/empty')
}
