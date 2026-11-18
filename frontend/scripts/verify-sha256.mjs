#!/usr/bin/env node
// TD6：sha256.js 与 node:crypto 持续对拍。
// 用法（workdir=frontend）：node scripts/verify-sha256.mjs
// 生成 20 组随机向量（长度 0-200000 字节，覆盖中文、二进制、空输入、SHA-256 填充边界），
// 分别验证 WebCrypto 路径、纯 JS 路径、增量分片路径，全部一致输出 PASS 退出 0，否则 FAIL 退出 1。

import { createHash, randomBytes } from 'node:crypto'
import { Sha256, sha256Hex, sha256PureJs } from '../src/utils/sha256.js'

const CASE_COUNT = 20
// 覆盖 0、填充边界（55/56/63/64/119/120）与随机长度
const BOUNDARY_LENGTHS = [0, 1, 55, 56, 63, 64, 65, 119, 120, 128]
const MAX_RANDOM_LENGTH = 200000
const CHINESE_CHARS = '个人云盘文件存储与分享系统测试用例中文哈希对拍随机向量'

function randomInt(max) {
  return randomBytes(4).readUInt32BE(0) % (max + 1)
}

function makeCase(index) {
  const length = index < BOUNDARY_LENGTHS.length
    ? BOUNDARY_LENGTHS[index]
    : randomInt(MAX_RANDOM_LENGTH)
  const kind = index % 3
  let bytes
  if (kind === 0) {
    bytes = randomBytes(length)
  } else if (kind === 1) {
    // 中文文本（UTF-8 多字节）
    let text = ''
    for (let i = 0; i < length; i += 1) {
      text += CHINESE_CHARS[randomInt(CHINESE_CHARS.length - 1)]
    }
    bytes = Buffer.from(text, 'utf8').subarray(0, length)
  } else {
    // 混合二进制：随机字节 + 中文片段
    const random = randomBytes(Math.ceil(length / 2))
    const text = Buffer.from(CHINESE_CHARS.repeat(Math.ceil(length / 3) + 1), 'utf8')
    bytes = Buffer.concat([random, text]).subarray(0, length)
  }
  return { index, kind, length, bytes }
}

function expectedHex(bytes) {
  return createHash('sha256').update(bytes).digest('hex')
}

function toArrayBuffer(buffer) {
  return buffer.buffer.slice(buffer.byteOffset, buffer.byteOffset + buffer.byteLength)
}

async function incrementalHex(bytes) {
  const hasher = new Sha256()
  let offset = 0
  while (offset < bytes.length) {
    const step = 1 + randomInt(997)
    hasher.update(bytes.subarray(offset, Math.min(offset + step, bytes.length)))
    offset += step
  }
  return hasher.digestHex()
}

let failed = 0
for (let i = 0; i < CASE_COUNT; i += 1) {
  const testCase = makeCase(i)
  const expected = expectedHex(testCase.bytes)
  const inputVariants = [
    { name: 'Uint8Array', input: new Uint8Array(testCase.bytes) },
    { name: 'ArrayBuffer', input: toArrayBuffer(testCase.bytes) },
    { name: 'Blob', input: new Blob([testCase.bytes]) }
  ]
  for (const variant of inputVariants) {
    const actual = await sha256Hex(variant.input)
    if (actual !== expected) {
      failed += 1
      console.error(`FAIL case=${testCase.index} kind=${testCase.kind} len=${testCase.length} input=${variant.name}`)
      console.error(`  expected=${expected}`)
      console.error(`  actual  =${actual}`)
    }
  }
  const pure = await sha256PureJs(new Uint8Array(testCase.bytes))
  if (pure !== expected) {
    failed += 1
    console.error(`FAIL(pureJs) case=${testCase.index} len=${testCase.length}`)
    console.error(`  expected=${expected}`)
    console.error(`  actual  =${pure}`)
  }
  const incremental = await incrementalHex(testCase.bytes)
  if (incremental !== expected) {
    failed += 1
    console.error(`FAIL(incremental) case=${testCase.index} len=${testCase.length}`)
    console.error(`  expected=${expected}`)
    console.error(`  actual  =${incremental}`)
  }
}

if (failed === 0) {
  console.log(`PASS sha256 对拍通过：${CASE_COUNT} 组向量 × (sha256Hex Uint8Array/ArrayBuffer/Blob + 纯 JS + 增量分片)`)
  process.exit(0)
} else {
  console.error(`FAIL 共 ${failed} 处不一致`)
  process.exit(1)
}
