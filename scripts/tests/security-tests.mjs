import { createHash, randomUUID } from 'node:crypto'
import { execFile, execFileSync } from 'node:child_process'
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { promisify } from 'node:util'

const exec = promisify(execFile)
const BASE = (process.env.BASE || 'http://127.0.0.1:8080/api/v1').replace(/\/$/, '')
const RESULTS_FILE = resolve(process.env.RESULTS_FILE || '.tmp/security/security-results.json')
const PASSWORD = 'Sec@123456'
const REDIS_PASSWORD = process.env.REDIS_PASSWORD
const MYSQL_PASSWORD = process.env.MYSQL_PASSWORD
const S3_ACCESS_KEY = process.env.S3_ACCESS_KEY || 'clouddrive'
const S3_SECRET_KEY = process.env.S3_SECRET_KEY
for (const [name, value] of Object.entries({ REDIS_PASSWORD, MYSQL_PASSWORD, S3_SECRET_KEY })) {
  if (!value) throw new Error(`缺少环境变量 ${name}（从 deploy/.env 读取后重试）`)
}
const COMPOSE = ['compose', '--env-file', 'deploy/.env', '-f', 'deploy/docker-compose.yml']
const results = []
let failures = 0
const sha256 = (value) => createHash('sha256').update(value).digest('hex')
const sleep = (ms) => new Promise(resolve => setTimeout(resolve, ms))

async function api(method, path, opts = {}) {
  const headers = { ...(opts.headers || {}) }
  if (opts.token) headers.Authorization = 'Bearer ' + opts.token
  let payload
  if (opts.form) payload = opts.form
  else if (opts.body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = JSON.stringify(opts.body)
  }
  const res = await fetch(BASE + path, {
    method, headers, body: payload, redirect: 'manual', signal: AbortSignal.timeout(opts.timeout || 30000)
  })
  const contentType = res.headers.get('content-type') || ''
  let data = null
  let text = ''
  if (contentType.includes('application/json')) {
    try { data = await res.json() } catch { text = '' }
  } else text = await res.text()
  return { status: res.status, data, text, location: res.headers.get('location'), headers: res.headers }
}

function record(id, area, desc, expected, actual, ok, extra) {
  results.push({ id, area, desc, expected, actual, ok, extra: extra ?? null })
  if (!ok) {
    failures++
    console.log(`FAIL ${id} ${desc} | expected=${expected} | actual=${actual}`)
  }
}
function expect(id, area, desc, expected, got, predicate, extra) {
  record(id, area, desc, expected, summarize(got), predicate(got), extra)
}
function summarize(got) {
  if (!got) return 'null'
  return `HTTP ${got.status} code=${got.data?.code ?? (got.location ? 'redirect' : '?')}`
}
const codeIs = (got, ...codes) => codes.includes(got.data?.code)

async function run(command, args, options = {}) {
  return exec(command, args, { maxBuffer: 1024 * 1024, ...options })
}
async function composeUpBackend(extraEnv = {}) {
  await run('docker', [...COMPOSE, 'up', '-d', '--no-deps', 'backend'], { env: { ...process.env, ...extraEnv } })
  await waitHealth()
}
async function waitHealth() {
  for (let i = 0; i < 60; i++) {
    try {
      const health = await api('GET', '/health', { timeout: 5000 })
      if (health.status === 200 && codeIs(health, 0)) return
    } catch {}
    await sleep(1000)
  }
  throw new Error('后端健康检查超时')
}
async function sql(statement) {
  const { stdout } = await run('docker', ['exec', '-e', `MYSQL_PWD=${MYSQL_PASSWORD}`, 'cloud-drive-mysql',
    'mysql', '-ucloud', '-D', 'cloud_drive', '-N', '-B', '-e', statement])
  return stdout.trim()
}
function awsArgs(args) {
  return ['run', '--rm', '--network', 'cloud-drive_cloud-drive-net',
    '-e', `AWS_ACCESS_KEY_ID=${S3_ACCESS_KEY}`, '-e', `AWS_SECRET_ACCESS_KEY=${S3_SECRET_KEY}`,
    '-e', 'AWS_DEFAULT_REGION=us-east-1', 'amazon/aws-cli:latest', '--endpoint-url', 'http://seaweedfs:8333', ...args]
}
async function objectExists(key) {
  try {
    await run('docker', awsArgs(['s3api', 'head-object', '--bucket', 'cloud-drive', '--key', key]))
    return true
  } catch { return false }
}
async function waitS3() {
  for (let i = 0; i < 60; i++) {
    try {
      await run('docker', awsArgs(['s3api', 'head-bucket', '--bucket', 'cloud-drive']))
      return
    } catch {}
    await sleep(1000)
  }
  throw new Error('SeaweedFS 恢复超时')
}
async function waitRedis() {
  for (let i = 0; i < 60; i++) {
    try {
      const { stdout } = await run('docker', ['exec', 'cloud-drive-redis', 'redis-cli', '-a', REDIS_PASSWORD, 'ping'])
      if (stdout.includes('PONG')) return
    } catch {}
    await sleep(1000)
  }
  throw new Error('Redis 恢复超时')
}
async function waitFor(predicate, description) {
  for (let i = 0; i < 60; i++) {
    if (await predicate()) return
    await sleep(1000)
  }
  throw new Error('等待条件超时: ' + description)
}

async function register(prefix) {
  const name = prefix + randomUUID().replace(/-/g, '').slice(0, 10)
  const registered = await api('POST', '/auth/register', { body: { username: name, nickname: '安全测试', password: PASSWORD } })
  if (!codeIs(registered, 0)) throw new Error('注册测试账号失败: ' + summarize(registered))
  const login = await api('POST', '/auth/login', { body: { username: name, password: PASSWORD } })
  if (!codeIs(login, 0)) throw new Error('登录测试账号失败: ' + summarize(login))
  return { name, token: login.data.data.token }
}
async function upload(token, name, content, folderId = 0) {
  const buffer = Buffer.from(content)
  const hash = sha256(buffer)
  const init = await api('POST', '/files/upload/init', {
    token, body: { fileName: name, fileSize: buffer.length, sha256: hash, folderId, chunkSize: 5242880 }
  })
  if (!codeIs(init, 0)) throw new Error('上传初始化失败: ' + summarize(init))
  const uploadId = init.data.data.uploadId
  const form = new FormData()
  form.append('uploadId', uploadId)
  form.append('chunkIndex', '0')
  form.append('chunk', new Blob([buffer]), name)
  form.append('chunkSha256', hash)
  const chunk = await api('POST', '/files/upload/chunk', { token, form })
  if (!codeIs(chunk, 0)) throw new Error('分片上传失败: ' + summarize(chunk))
  const merge = await api('POST', '/files/upload/merge', { token, body: { uploadId } })
  if (!codeIs(merge, 0)) throw new Error('合并失败: ' + summarize(merge))
  return merge.data.data
}

let A
let B
let redisStopped = false
let s3Stopped = false
let schedulerChanged = false
try {
  A = await register('seca')
  B = await register('secb')
  const C = await register('secc')
  const D = await register('secd')
  const E = await register('sece')
  A.file = await upload(A.token, 'a-secret.txt', 'top secret')
  A.fileId = A.file.id || A.file.fileId
  A.folderId = (await api('POST', '/folders', {
    token: A.token, body: { name: 'sec-folder-' + randomUUID().slice(0, 6), parentId: 0 }
  })).data.data.id

  let response = await api('GET', '/files')
  expect('S-01', '认证', '未登录访问受保护接口', '401/20002', response, g => g.status === 401 && codeIs(g, 20002))
  response = await api('GET', '/files', { token: 'not.a.jwt' })
  expect('S-02', '认证', '伪造 JWT', '401/20002', response, g => g.status === 401 && codeIs(g, 20002))
  const tampered = A.token.slice(0, -2) + (A.token.endsWith('a') ? 'bb' : 'aa')
  response = await api('GET', '/files', { token: tampered })
  expect('S-03', '认证', '篡改 JWT 签名', '401/20002', response, g => g.status === 401 && codeIs(g, 20002))
  await api('POST', '/auth/logout', { token: C.token })
  response = await api('GET', '/files', { token: C.token })
  expect('S-04', '认证', '退出后重放 Token', '401/20002', response, g => g.status === 401 && codeIs(g, 20002))
  const loginCodes = []
  for (let i = 0; i < 5; i++) {
    const failure = await api('POST', '/auth/login', { body: { username: D.name, password: 'Wrong' + i + '!' } })
    loginCodes.push(failure.data?.code)
  }
  response = await api('POST', '/auth/login', { body: { username: D.name, password: PASSWORD } })
  expect('S-05', '认证', '五次错误密码后正确密码仍锁定', '20008', response, g => codeIs(g, 20008), { loginCodes })
  response = await api('POST', '/auth/register', { body: { username: 'wk' + randomUUID().slice(0, 8), password: '123' } })
  expect('S-06', '认证', '弱口令注册拒绝', '10001', response, g => codeIs(g, 10001))

  const idor = [
    ['S-07', 'GET', `/files/${A.fileId}`, undefined, '查看他人文件详情'],
    ['S-08', 'GET', `/files/${A.fileId}/download/url`, undefined, '获取他人下载地址'],
    ['S-09', 'PUT', `/files/${A.fileId}/rename`, { name: 'x.txt' }, '重命名他人文件'],
    ['S-10', 'POST', `/files/${A.fileId}/copy`, { folderId: 0 }, '复制他人文件'],
    ['S-11', 'DELETE', `/files/${A.fileId}`, undefined, '删除他人文件'],
    ['S-12', 'GET', `/files/${A.fileId}/versions`, undefined, '查看他人文件版本']
  ]
  for (const [id, method, path, body, desc] of idor) {
    response = await api(method, path, { token: B.token, body })
    expect(id, '越权', desc, '30001', response, g => codeIs(g, 30001))
  }
  response = await api('GET', '/files?folderId=' + A.folderId, { token: B.token })
  expect('S-13', '越权', '访问他人文件夹', '30004', response, g => codeIs(g, 30004))

  response = await api('POST', '/shares', { token: A.token, body: {
    targetType: 1, targetId: A.fileId, permission: 'DOWNLOAD', extractCode: '2468', expireDays: 7, maxDownloads: 0
  } })
  A.shareId = response.data.data.id
  A.code = response.data.data.shareCode
  response = await api('GET', '/shares/' + A.shareId, { token: B.token })
  expect('S-14', '越权', '查看他人分享', '40001', response, g => codeIs(g, 40001))
  response = await api('DELETE', '/shares/' + A.shareId, { token: B.token })
  expect('S-15', '越权', '取消他人分享', '40001', response, g => codeIs(g, 40001))

  response = await api('GET', '/s/' + A.code)
  expect('S-16', 'E5', '验码前仅最小公开元数据', 'needExtractCode=true 且无敏感字段', response, g => {
    const meta = g.data?.data || {}
    return codeIs(g, 0) && meta.needExtractCode === true && ['fileName', 'fileSize', 'expireTime', 'targetType', 'permission']
      .every(key => meta[key] === undefined)
  })
  const badCodes = []
  for (let i = 0; i < 6; i++) {
    const bad = await api('POST', `/s/${A.code}/verify`, { body: { extractCode: '00' + (10 + i) } })
    badCodes.push(bad.data?.code)
  }
  response = await api('POST', `/s/${A.code}/verify`, { body: { extractCode: '2468' } })
  expect('S-17', 'E5', '前五次错误后锁定，第六次与正确码均 40006', '40006', response,
    g => codeIs(g, 40006) && badCodes.slice(0, 5).every(code => code === 40002) && badCodes[5] === 40006, { badCodes })

  response = await api('POST', '/shares', { token: A.token, body: {
    targetType: 1, targetId: A.fileId, permission: 'DOWNLOAD', extractCode: '8888', expireDays: 7, maxDownloads: 1
  } })
  A.secondCode = response.data.data.shareCode
  response = await api('GET', `/s/${A.secondCode}/preview`)
  expect('S-18', '分享', '缺少票据预览', '40002', response, g => codeIs(g, 40002))
  const verified = await api('POST', `/s/${A.secondCode}/verify`, { body: { extractCode: '8888' } })
  A.ticket = verified.data.data.accessToken
  response = await api('GET', '/s/' + A.secondCode, { token: A.ticket })
  expect('S-19', 'E5', 'Header 验票后返回完整元数据', 'fileName=a-secret.txt', response,
    g => codeIs(g, 0) && g.data?.data?.fileName === 'a-secret.txt')
  response = await api('GET', `/s/${A.secondCode}/preview`, {
    token: A.ticket, headers: { Accept: 'application/json' }
  })
  expect('S-20', 'E5', 'Header + JSON 获取预览签名 URL', 'code=0 + url', response,
    g => codeIs(g, 0) && !!g.data?.data?.url)
  response = await api('GET', `/s/${A.secondCode}/preview?accessToken=${encodeURIComponent(A.ticket)}`)
  expect('S-21', 'E5', '旧 query 票据兼容 302', '302 + Location', response, g => g.status === 302 && !!g.location)
  response = await api('GET', `/s/${A.secondCode}/download`, {
    token: A.ticket, headers: { Accept: 'application/json' }
  })
  const signedDownload = response.data?.data?.url
  expect('S-22', 'E5', 'Header + JSON 获取下载签名 URL', 'code=0 + url', response, g => codeIs(g, 0) && !!signedDownload)
  response = await api('GET', `/s/${A.secondCode}/download?accessToken=${encodeURIComponent(A.ticket)}`)
  expect('S-23', '分享', '第二次下载超过次数上限', '40004', response, g => codeIs(g, 40004))
  const tamperUrl = String(signedDownload).replace(/X-Amz-Signature=[^&]+/, 'X-Amz-Signature=deadbeef')
  const tamperedResponse = await fetch(tamperUrl)
  record('S-24', '分享', '篡改签名 URL 被 S3 拒绝', '400/403', 'HTTP ' + tamperedResponse.status,
    [400, 403].includes(tamperedResponse.status))
  response = await api('GET', `/s/${A.secondCode}/preview`, { token: 'invalid-ticket' })
  expect('S-25', 'E5', '无效 Header 票据拒绝', '40002', response, g => codeIs(g, 40002))
  response = await api('GET', '/s/NOTEXIST')
  expect('S-26', '分享', '不存在分享返回 40001', '40001', response, g => codeIs(g, 40001))

  response = await api('POST', '/shares', { token: A.token, body: { targetType: 2, targetId: A.folderId, permission: 'UPLOAD' } })
  A.uploadCode = response.data.data.shareCode

  response = await api('POST', '/files/upload/init', { token: A.token, body: {
    fileName: '../../evil.sh', fileSize: 20, sha256: sha256('evil'), folderId: 0, chunkSize: 5242880
  } })
  expect('S-27', 'E6', '路径穿越脚本文件直接拒绝', '10001', response, g => codeIs(g, 10001))
  const mismatchData = Buffer.from('hash-mismatch-payload')
  response = await api('POST', '/files/upload/init', { token: A.token, body: {
    fileName: 'mismatch.zip', fileSize: mismatchData.length, sha256: 'a'.repeat(64), folderId: 0, chunkSize: 5242880
  } })
  const mismatchId = response.data.data.uploadId
  const mismatchForm = new FormData()
  mismatchForm.append('uploadId', mismatchId)
  mismatchForm.append('chunkIndex', '0')
  mismatchForm.append('chunk', new Blob([mismatchData]), 'chunk')
  mismatchForm.append('chunkSha256', sha256(mismatchData))
  await api('POST', '/files/upload/chunk', { token: A.token, form: mismatchForm })
  response = await api('POST', '/files/upload/merge', { token: A.token, body: { uploadId: mismatchId } })
  expect('S-28', '上传', '合并内容与声明 SHA-256 不符', '30010', response, g => codeIs(g, 30010))
  response = await api('POST', '/files/upload/init', { token: A.token, body: {
    fileName: 'huge.zip', fileSize: 3 * 1024 * 1024 * 1024, sha256: 'a'.repeat(64), folderId: 0
  } })
  expect('S-29', '上传', '声明 3GB 超过单文件上限', '30003', response, g => codeIs(g, 30003))
  const noAuthForm = new FormData()
  noAuthForm.append('uploadId', 'x')
  noAuthForm.append('chunkIndex', '0')
  noAuthForm.append('chunk', new Blob(['x']), 'chunk')
  response = await api('POST', '/files/upload/chunk', { form: noAuthForm })
  expect('S-30', '上传', '未登录上传分片', '401/20002', response, g => g.status === 401 && codeIs(g, 20002))

  for (const [id, name] of [['S-31', 'evil.exe'], ['S-32', 'evil.sh']]) {
    response = await api('POST', '/files/upload/init', { token: A.token, body: {
      fileName: name, fileSize: 10, sha256: 'b'.repeat(64), folderId: 0
    } })
    expect(id, 'E6', `分片初始化拒绝 ${name}`, '10001', response, g => codeIs(g, 10001))
  }
  for (const [id, name, mime] of [
    ['S-33', 'evil.exe', 'application/octet-stream'], ['S-34', 'evil.sh', 'application/octet-stream'],
    ['S-35', 'mime.txt', 'application/x-msdownload']
  ]) {
    const form = new FormData()
    form.append('file', new Blob(['blocked'], { type: mime }), name)
    response = await api('POST', `/s/${A.uploadCode}/upload`, { form })
    expect(id, 'E6', `游客投递拒绝 ${name} / ${mime}`, '10001', response, g => codeIs(g, 10001))
  }

  const part = Buffer.alloc(1024 * 1024, 97)
  const largeForm = new FormData()
  const largeName = 'stream-20mb-' + randomUUID().slice(0, 6) + '.txt'
  largeForm.append('file', new Blob(Array.from({ length: 20 }, () => part), { type: 'text/plain' }), largeName)
  response = await api('POST', `/s/${A.uploadCode}/upload`, { form: largeForm, timeout: 120000 })
  A.guestFileId = response.data?.data?.fileId
  expect('S-36', 'E2/E6', '20MB multipart 流式游客投递成功', 'code=0 + 20971520B', response,
    g => codeIs(g, 0) && g.data?.data?.size === 20 * 1024 * 1024)
  response = await api('GET', `/s/${A.uploadCode}/items`)
  expect('S-37', 'E2', '投递文件出现在分享目录', 'items 含新文件', response,
    g => codeIs(g, 0) && g.data?.data?.some(item => item.fileId === A.guestFileId))

  const cors = await fetch(BASE + '/files', { method: 'OPTIONS', headers: {
    Origin: 'https://evil.example.com', 'Access-Control-Request-Method': 'GET', 'Access-Control-Request-Headers': 'authorization'
  } })
  const allowOrigin = cors.headers.get('access-control-allow-origin')
  const allowCredentials = cors.headers.get('access-control-allow-credentials')
  record('S-38', 'CORS', '恶意来源不获得跨域凭证权限', '无凭证且不回显恶意 Origin',
    `origin=${allowOrigin}, credentials=${allowCredentials}`,
    allowCredentials !== 'true' && allowOrigin !== 'https://evil.example.com')

  await run('docker', ['stop', 'cloud-drive-redis'])
  redisStopped = true
  try {
    response = await api('GET', '/files', { token: A.token })
    expect('S-39', 'E1', 'Redis 宕机时受保护接口 fail-closed', '401', response, g => g.status === 401 && codeIs(g, 20002))
    response = await api('POST', '/auth/login', { body: { username: E.name, password: PASSWORD } })
    expect('S-40', 'E1', 'Redis 宕机时登录计数不可用则拒绝', '50000', response, g => codeIs(g, 50000))
  } finally {
    await run('docker', ['start', 'cloud-drive-redis'])
    redisStopped = false
    await waitRedis()
  }
  response = await api('GET', '/files', { token: A.token })
  expect('S-41', 'E1', 'Redis 恢复后受保护接口恢复', '200/0', response, g => g.status === 200 && codeIs(g, 0))

  const s3Init = await api('POST', '/files/upload/init', { token: A.token, body: {
    fileName: 's3-outage.txt', fileSize: 4, sha256: sha256('test'), folderId: 0
  } })
  const s3UploadId = s3Init.data.data.uploadId
  await run('docker', ['stop', 'cloud-drive-seaweedfs'])
  s3Stopped = true
  try {
    const form = new FormData()
    form.append('uploadId', s3UploadId)
    form.append('chunkIndex', '0')
    form.append('chunk', new Blob(['test']), 'chunk')
    response = await api('POST', '/files/upload/chunk', { token: A.token, form })
    expect('S-42', 'E7', 'S3 宕机时上传返回存储不可用', '50001', response, g => codeIs(g, 50001))
  } finally {
    await run('docker', ['start', 'cloud-drive-seaweedfs'])
    s3Stopped = false
    await waitS3()
  }
  const recoveredUpload = await upload(A.token, 's3-recovered.txt', 'recovered')
  record('S-43', 'E7', 'S3 恢复后上传链路恢复', 'fileId', recoveredUpload.id || recoveredUpload.fileId,
    !!(recoveredUpload.id || recoveredUpload.fileId))

  const expired = await upload(A.token, 'expired-31d.txt', 'expired')
  const fresh = await upload(A.token, 'fresh-1d.txt', 'fresh')
  const expiredId = expired.id || expired.fileId
  const freshId = fresh.id || fresh.fileId
  await api('DELETE', '/files/' + expiredId, { token: A.token })
  await api('DELETE', '/files/' + freshId, { token: A.token })
  await sql(`UPDATE file_info SET deleted_time=DATE_SUB(NOW(), INTERVAL 31 DAY) WHERE id=${Number(expiredId)}`)
  const beforeCleanup = await api('GET', '/users/me', { token: A.token })
  const usedBefore = beforeCleanup.data.data.usedBytes
  const orphanKey = 'test/security/orphan-' + randomUUID()
  execFileSync('docker', awsArgs(['s3', 'cp', '-', 's3://cloud-drive/' + orphanKey]), { input: 'orphan' })
  const referencedSha = A.file.sha256 || (await api('GET', '/files/' + A.fileId, { token: A.token })).data.data.sha256
  const referencedKey = referencedSha.substring(0, 2) + '/' + referencedSha.substring(2, 4) + '/' + referencedSha

  await composeUpBackend({
    STORAGE_GC_ENABLED: 'true', STORAGE_GC_CRON: '0/5 * * * * *', STORAGE_GC_GRACE_DAYS: '0',
    RECYCLE_CLEANUP_ENABLED: 'true', RECYCLE_CLEANUP_CRON: '0/5 * * * * *', RECYCLE_RETENTION_DAYS: '30'
  })
  schedulerChanged = true
  try {
    await waitFor(async () => !(await objectExists(orphanKey)), 'GC 删除孤儿对象')
    record('S-44', 'E3', '手工孤儿对象被补偿任务清理', '对象不存在', orphanKey, !(await objectExists(orphanKey)))
    record('S-45', 'E3', '正常 file_info 引用对象不被 GC 删除', '对象存在', referencedKey, await objectExists(referencedKey))
    await waitFor(async () => (await sql(`SELECT COUNT(*) FROM file_info WHERE id=${Number(expiredId)}`)) === '0', '到期回收站记录清理')
    record('S-46', 'E4', '31 天前回收站记录被自动清理', 'count=0', expiredId,
      (await sql(`SELECT COUNT(*) FROM file_info WHERE id=${Number(expiredId)}`)) === '0')
    record('S-47', 'E4', '未到期回收站记录保留', 'count=1', freshId,
      (await sql(`SELECT COUNT(*) FROM file_info WHERE id=${Number(freshId)} AND is_deleted=1`)) === '1')
    const afterCleanup = await api('GET', '/users/me', { token: A.token })
    const usedAfter = afterCleanup.data.data.usedBytes
    record('S-48', 'E4', '自动清理按到期文件大小释放配额', `减少 ${Buffer.from('expired').length}B`,
      `${usedBefore} -> ${usedAfter}`, usedBefore - usedAfter === Buffer.from('expired').length)
  } finally {
    await composeUpBackend()
    schedulerChanged = false
  }
  response = await api('GET', '/health')
  expect('S-49', 'E7', '故障与调度演练后恢复默认生产配置', '200/0', response, g => g.status === 200 && codeIs(g, 0))
} catch (error) {
  failures++
  results.push({ id: 'FATAL', area: '执行', desc: '脚本执行异常', expected: '无异常', actual: error.message, ok: false })
  console.error('FATAL', error)
} finally {
  if (redisStopped) await run('docker', ['start', 'cloud-drive-redis']).catch(() => {})
  if (s3Stopped) await run('docker', ['start', 'cloud-drive-seaweedfs']).catch(() => {})
  if (schedulerChanged) await composeUpBackend().catch(() => {})
  mkdirSync(dirname(RESULTS_FILE), { recursive: true })
  writeFileSync(RESULTS_FILE, JSON.stringify({ total: results.length, pass: results.length - failures, fail: failures, results }, null, 2))
  console.log('SEC SUMMARY ' + JSON.stringify({ total: results.length, pass: results.length - failures, fail: failures }))
  if (failures) process.exitCode = 1
}
