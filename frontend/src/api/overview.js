import request from './request'

/** 我的空间概览（docs/15 用户端数据可用子集）。 */
export function getMyOverview() {
  return request.get('/users/me/overview')
}