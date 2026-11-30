#!/usr/bin/env node
/**
 * 演示数据种子脚本（幂等，可重复执行）。
 * 用法：node scripts/seed-demo.mjs
 * 环境变量：BASE（默认 http://127.0.0.1:8090/api/v1）、ASSETS（默认 scripts/demo-assets）
 * 前置：compose 栈已启动（deploy/docker-compose.yml）；演示素材已内置在 scripts/demo-assets/。
 */
import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const BASE = process.env.BASE || 'http://127.0.0.1:8090/api/v1';
const ASSETS = process.env.ASSETS || fileURLToPath(new URL('./demo-assets', import.meta.url));
const PASSWORD = 'Demo@123456';

async function api(method, path, opts = {}) {
  const headers = {};
  if (opts.token) headers['Authorization'] = 'Bearer ' + opts.token;
  let body;
  if (opts.form) body = opts.form;
  else if (opts.body !== undefined) { headers['Content-Type'] = 'application/json'; body = JSON.stringify(opts.body); }
  const res = await fetch(BASE + path, { method, headers, body });
  const ct = res.headers.get('content-type') || '';
  const data = ct.includes('json') ? await res.json().catch(() => null) : await res.text();
  return { status: res.status, data };
}
const sha256 = (b) => createHash('sha256').update(b).digest('hex');
const step = [];

async function ensureUser(username, nickname) {
  const res = await api('POST', '/auth/register', { body: { username, nickname, password: PASSWORD } });
  step.push('用户 ' + username + ' → ' + (res.data && res.data.code === 0 ? '新建' : '已存在/跳过(' + (res.data && res.data.code) + ')'));
}

async function ensureFolder(token, name, parentId, tree) {
  const found = findFolder(tree, name, parentId);
  if (found) return found;
  const res = await api('POST', '/folders', { token, body: { parentId, name } });
  step.push('目录 ' + name + ' → 新建 id=' + res.data.data.id);
  return res.data.data.id;
}
function findFolder(nodes, name, parentId) {
  for (const n of nodes || []) {
    if (n.name === name && (n.parentId ?? 0) === parentId) return n.id;
    const hit = findFolder(n.children, name, parentId);
    if (hit) return hit;
  }
  return null;
}

async function ensureUpload(token, name, folderId) {
  const list = await api('GET', '/files?folderId=' + folderId + '&page=1&size=100', { token });
  const hit = (list.data.data.records || []).find((f) => f.name === name);
  if (hit) { step.push('文件 ' + name + ' → 已存在 id=' + hit.id); return hit.id; }
  const buf = readFileSync(path.join(ASSETS, name));
  const hash = sha256(buf);
  const init = await api('POST', '/files/upload/init', { token, body: { fileName: name, fileSize: buf.length, sha256: hash, folderId, chunkSize: 5242880, fileId: null } });
  if (init.data.code !== 0) throw new Error('init ' + name + ': ' + JSON.stringify(init.data));
  if (init.data.data.instant) { step.push('文件 ' + name + ' → 秒传 id=' + init.data.data.fileId); return init.data.data.fileId; }
  const uploadId = init.data.data.uploadId;
  const fd = new FormData();
  fd.append('uploadId', uploadId);
  fd.append('chunkIndex', '0');
  fd.append('chunk', new Blob([buf]), name);
  const up = await api('POST', '/files/upload/chunk', { token, form: fd });
  if (up.data.code !== 0) throw new Error('chunk ' + name + ': ' + JSON.stringify(up.data));
  const merge = await api('POST', '/files/upload/merge', { token, body: { uploadId } });
  if (merge.data.code !== 0) throw new Error('merge ' + name + ': ' + JSON.stringify(merge.data));
  const id = merge.data.data.fileId || merge.data.data.id;
  step.push('文件 ' + name + ' → 上传 ' + buf.length + 'B id=' + id);
  return id;
}

async function ensureTag(token, name, color) {
  const list = await api('GET', '/tags', { token });
  const hit = (list.data.data || []).find((t) => t.name === name);
  if (hit) return hit.id;
  const res = await api('POST', '/tags', { token, body: { name, color } });
  step.push('标签 ' + name + ' → 新建 id=' + res.data.data.id);
  return res.data.data.id;
}

async function main() {
  await ensureUser('demo', '演示用户');
  await ensureUser('demo2', '协作用户');
  const login = await api('POST', '/auth/login', { body: { username: 'demo', password: PASSWORD } });
  const token = login.data.data.token;

  const tree = (await api('GET', '/folders/tree', { token })).data.data;
  const f1 = await ensureFolder(token, '项目资料', 0, tree);
  const f2 = await ensureFolder(token, '设计稿', 0, tree);

  const ids = {};
  for (const [name, folder] of [['项目周报-第12周.docx', f1], ['容量规划.xlsx', f1], ['答辩材料.zip', f1], ['系统架构图.png', f2], ['接口测试结果.csv', 0], ['评审会议纪要.md', 0]]) {
    ids[name] = await ensureUpload(token, name, folder);
  }

  const t1 = await ensureTag(token, '重要', '#f56c6c');
  const t2 = await ensureTag(token, '周报', '#409eff');
  let r = await api('PUT', '/files/' + ids['项目周报-第12周.docx'] + '/tags', { token, body: { tagIds: [t1, t2] } });
  step.push('标签绑定 周报 → ' + r.data.code);
  r = await api('PUT', '/files/' + ids['系统架构图.png'] + '/tags', { token, body: { tagIds: [t1] } });
  step.push('标签绑定 架构图 → ' + r.data.code);

  const shares = await api('GET', '/shares?page=1&size=50', { token });
  const exist = (shares.data.data.records || []).find((s) => s.targetType === 1 && s.targetId === ids['项目周报-第12周.docx'] && s.status === 1);
  if (!exist) {
    const share = await api('POST', '/shares', { token, body: { targetType: 1, targetId: ids['项目周报-第12周.docx'], permission: 'DOWNLOAD', extractCode: null, expireDays: 30, maxDownloads: 0 } });
    step.push('分享 → ' + share.data.data.shareUrl);
  } else {
    step.push('分享 → 已存在 ' + exist.shareUrl);
  }

  const me = await api('GET', '/users/me', { token });
  const root = await api('GET', '/files?folderId=0&page=1&size=100', { token });
  console.log(JSON.stringify({ steps: step, rootFiles: root.data.data.total, usedBytes: me.data.data.usedBytes, quotaBytes: me.data.data.quotaBytes }, null, 2));
}
main().catch((e) => { console.error('SEED FAILED: ' + e.message); process.exit(1); });
