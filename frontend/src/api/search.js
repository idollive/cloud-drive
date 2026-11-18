import request from './request'

/**
 * 全局检索：keyword/type/startTime/endTime/sizeMin/sizeMax/tagId/page/size
 * startTime/endTime 格式 yyyy-MM-dd HH:mm:ss；sizeMin/sizeMax 单位为字节。
 */
export function searchFiles(params) {
  return request.get('/search', { params })
}
