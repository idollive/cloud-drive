#!/usr/bin/env node
/**
 * 阶段 G3：性能复测脚本（入库版，替代阶段 D 的 .tmp/perf 临时脚本）。
 *
 * 用法：
 *   node scripts/tests/perf.mjs
 *   BASE=http://127.0.0.1:8080 ITER=200 CONC=10 node scripts/tests/perf.mjs
 *   SKIP_UPLOAD=1 node scripts/tests/perf.mjs
 *
 * 输出：文件列表 / 关键词检索 / 10 并发列表 的 p50/p95/p99（毫秒），以及并发上传成功率。
 * 结论口径：列表 P95 ≤ 7.4ms（阶段 D 基线 6.15ms + 20%）。
 */
import { randomBytes, createHash, randomUUID } from 'node:crypto';

const BASE = (process.env.BASE || 'http://127.0.0.1:8080').replace(/\/$/, '');
const ITER = Number(process.env.ITER || 200);
const SEARCH_ITER = Number(process.env.SEARCH_ITER || 100);
const CONC = Number(process.env.CONC || 10);
const UPLOAD_CONC = Number(process.env.UPLOAD_CONC || 10);
const USERNAME = process.env.CD_USERNAME || 'demo';
const PASSWORD = process.env.CD_PASSWORD || 'Demo@123456';
const SKIP_UPLOAD = process.env.SKIP_UPLOAD === '1';

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const index = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1));
  return sorted[index];
}

function summarize(label, samples) {
  const sorted = [...samples].sort((a, b) => a - b);
  const avg = samples.reduce((sum, v) => sum + v, 0) / samples.length;
  return {
    label,
    samples: sorted.length,
    p50: percentile(sorted, 50),
    p95: percentile(sorted, 95),
    p99: percentile(sorted, 99),
    max: sorted[sorted.length - 1],
    avg,
  };
}

async function login() {
  const response = await fetch(`${BASE}/api/v1/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: USERNAME, password: PASSWORD }),
  });
  const body = await response.json();
  if (body.code !== 0) throw new Error(`登录失败: ${JSON.stringify(body)}`);
  return body.data.token;
}

async function timed(url, token) {
  const start = performance.now();
  const response = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
  await response.arrayBuffer();
  const elapsed = performance.now() - start;
  if (!response.ok) throw new Error(`${url} -> HTTP ${response.status}`);
  return elapsed;
}

async function runSequential(label, url, iterations, token) {
  await timed(url, token); // warm-up
  const samples = [];
  for (let i = 0; i < iterations; i++) {
    samples.push(await timed(url, token));
  }
  return summarize(label, samples);
}

async function runConcurrent(label, url, total, concurrency, token) {
  const samples = [];
  let cursor = 0;
  async function worker() {
    while (cursor < total) {
      cursor += 1;
      samples.push(await timed(url, token));
    }
  }
  const start = performance.now();
  await Promise.all(Array.from({ length: concurrency }, worker));
  const wall = performance.now() - start;
  return { ...summarize(label, samples), wall };
}

function sha256(buf) {
  return createHash('sha256').update(buf).digest('hex');
}

async function uploadOnce(token) {
  const content = randomBytes(1024);
  const sha = sha256(content);
  const fileName = `perf-${randomUUID()}.zip`;
  const auth = { Authorization: `Bearer ${token}` };

  const initResponse = await fetch(`${BASE}/api/v1/files/upload/init`, {
    method: 'POST',
    headers: { ...auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({ fileName, fileSize: content.length, sha256: sha, chunkSize: content.length }),
  });
  const init = await initResponse.json();
  if (init.code !== 0) throw new Error(`init 失败: ${JSON.stringify(init)}`);

  const form = new FormData();
  form.append('chunk', new Blob([content], { type: 'application/octet-stream' }), 'chunk0');
  form.append('uploadId', init.data.uploadId);
  form.append('chunkIndex', '0');
  form.append('chunkSha256', sha);
  const chunkResponse = await fetch(`${BASE}/api/v1/files/upload/chunk`, {
    method: 'POST',
    headers: auth,
    body: form,
  });
  const chunk = await chunkResponse.json();
  if (chunk.code !== 0) throw new Error(`chunk 失败: ${JSON.stringify(chunk)}`);

  const mergeResponse = await fetch(`${BASE}/api/v1/files/upload/merge`, {
    method: 'POST',
    headers: { ...auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({ uploadId: init.data.uploadId }),
  });
  const merge = await mergeResponse.json();
  if (merge.code !== 0) throw new Error(`merge 失败: ${JSON.stringify(merge)}`);

  // 清理造数，避免污染演示账号
  await fetch(`${BASE}/api/v1/files/${merge.data.id}`, { method: 'DELETE', headers: auth });
}

async function runUploads(token, concurrency) {
  let success = 0;
  const failures = [];
  await Promise.all(Array.from({ length: concurrency }, async () => {
    try {
      await uploadOnce(token);
      success += 1;
    } catch (error) {
      failures.push(error.message);
    }
  }));
  return { success, total: concurrency, failures };
}

function print(row) {
  const fmt = (v) => (typeof v === 'number' ? v.toFixed(2) : v);
  console.log(
    `${row.label.padEnd(18)} n=${String(row.samples).padEnd(5)} ` +
    `p50=${fmt(row.p50).padStart(8)}ms p95=${fmt(row.p95).padStart(8)}ms ` +
    `p99=${fmt(row.p99).padStart(8)}ms max=${fmt(row.max).padStart(8)}ms avg=${fmt(row.avg).padStart(8)}ms`
  );
}

async function main() {
  console.log(`[perf] BASE=${BASE} ITER=${ITER} SEARCH_ITER=${SEARCH_ITER} CONC=${CONC}`);
  const token = await login();
  print(await runSequential('文件列表', `${BASE}/api/v1/files?page=1&size=20`, ITER, token));
  print(await runSequential('关键词检索', `${BASE}/api/v1/search?keyword=a&page=1&size=20`, SEARCH_ITER, token));
  print(await runConcurrent('并发列表', `${BASE}/api/v1/files?page=1&size=20`, ITER, CONC, token));

  if (!SKIP_UPLOAD) {
    const upload = await runUploads(token, UPLOAD_CONC);
    console.log(`[perf] 并发上传 ${upload.success}/${upload.total} 成功` +
      (upload.failures.length ? `；失败: ${upload.failures.join(' | ')}` : ''));
    if (upload.success !== upload.total) process.exitCode = 1;
  }
}

main().catch((error) => {
  console.error('[perf] 失败:', error.message);
  process.exitCode = 1;
});
