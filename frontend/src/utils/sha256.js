// SHA-256 工具：优先使用 WebCrypto（crypto.subtle），不可用时回退纯 JS 实现。
// TD6：纯 JS 实现对拍由 scripts/verify-sha256.mjs 持续验证（node:crypto 为基准）。

const K = new Uint32Array([
  0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
  0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
  0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
  0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
  0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
  0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
  0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
  0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
])

const rotr = (x, n) => (x >>> n) | (x << (32 - n))

/** WebCrypto 是否可用（浏览器安全上下文 / Node >= 19 均为 true） */
function hasSubtle() {
  return typeof crypto !== 'undefined' && crypto.subtle && typeof crypto.subtle.digest === 'function'
}

function toHex(bytes) {
  let out = ''
  for (let i = 0; i < bytes.length; i += 1) {
    out += bytes[i].toString(16).padStart(2, '0')
  }
  return out
}

function isBlob(input) {
  return typeof Blob !== 'undefined' && input instanceof Blob
}

function isFile(input) {
  return typeof File !== 'undefined' && input instanceof File
}

/** 把 ArrayBuffer / TypedArray / Blob / File 统一转成 Uint8Array */
async function toBytes(input) {
  if (input instanceof Uint8Array) return input
  if (input instanceof ArrayBuffer) return new Uint8Array(input)
  if (ArrayBuffer.isView(input)) {
    return new Uint8Array(input.buffer, input.byteOffset, input.byteLength)
  }
  if (isBlob(input)) {
    return new Uint8Array(await input.arrayBuffer())
  }
  throw new TypeError('sha256Hex 不支持的输入类型：' + Object.prototype.toString.call(input))
}

/**
 * 增量 SHA-256（纯 JS），避免把大文件整体读入内存。
 */
export class Sha256 {
  constructor() {
    this.h = new Uint32Array([
      0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
      0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19
    ])
    this.buffer = new Uint8Array(64)
    this.bufferLength = 0
    this.bytesHashed = 0
    this.w = new Uint32Array(64)
  }

  update(data) {
    const bytes = data instanceof Uint8Array ? data : new Uint8Array(data)
    this.bytesHashed += bytes.length
    let offset = 0
    if (this.bufferLength > 0) {
      const need = 64 - this.bufferLength
      if (bytes.length < need) {
        this.buffer.set(bytes, this.bufferLength)
        this.bufferLength += bytes.length
        return this
      }
      this.buffer.set(bytes.subarray(0, need), this.bufferLength)
      this.process(this.buffer, 0)
      this.bufferLength = 0
      offset = need
    }
    while (offset + 64 <= bytes.length) {
      this.process(bytes, offset)
      offset += 64
    }
    if (offset < bytes.length) {
      this.buffer.set(bytes.subarray(offset), 0)
      this.bufferLength = bytes.length - offset
    }
    return this
  }

  process(block, offset) {
    const w = this.w
    for (let i = 0; i < 16; i++) {
      const j = offset + i * 4
      w[i] = (block[j] << 24) | (block[j + 1] << 16) | (block[j + 2] << 8) | block[j + 3]
    }
    for (let i = 16; i < 64; i++) {
      const s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >>> 3)
      const s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >>> 10)
      w[i] = (w[i - 16] + s0 + w[i - 7] + s1) | 0
    }
    let a = this.h[0], b = this.h[1], c = this.h[2], d = this.h[3]
    let e = this.h[4], f = this.h[5], g = this.h[6], h = this.h[7]
    for (let i = 0; i < 64; i++) {
      const S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25)
      const ch = (e & f) ^ (~e & g)
      const t1 = (h + S1 + ch + K[i] + w[i]) | 0
      const S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22)
      const maj = (a & b) ^ (a & c) ^ (b & c)
      const t2 = (S0 + maj) | 0
      h = g; g = f; f = e; e = (d + t1) | 0
      d = c; c = b; b = a; a = (t1 + t2) | 0
    }
    this.h[0] = (this.h[0] + a) | 0
    this.h[1] = (this.h[1] + b) | 0
    this.h[2] = (this.h[2] + c) | 0
    this.h[3] = (this.h[3] + d) | 0
    this.h[4] = (this.h[4] + e) | 0
    this.h[5] = (this.h[5] + f) | 0
    this.h[6] = (this.h[6] + g) | 0
    this.h[7] = (this.h[7] + h) | 0
  }

  digestHex() {
    const bits = this.bytesHashed * 8
    const padLength = this.bufferLength < 56 ? 56 - this.bufferLength : 120 - this.bufferLength
    const pad = new Uint8Array(padLength + 8)
    pad[0] = 0x80
    const high = Math.floor(bits / 0x100000000)
    const low = bits >>> 0
    const view = new DataView(pad.buffer)
    view.setUint32(padLength, high)
    view.setUint32(padLength + 4, low)
    this.update(pad)
    const out = new Uint8Array(32)
    const outView = new DataView(out.buffer)
    for (let i = 0; i < 8; i++) {
      outView.setUint32(i * 4, this.h[i])
    }
    return toHex(out)
  }
}

const FALLBACK_STREAM_STEP = 4 * 1024 * 1024
/** WebCrypto 一次性摘要的 Blob 大小上限（超出则走增量纯 JS，避免整文件占内存） */
const SUBTLE_BLOB_LIMIT = 64 * 1024 * 1024

/**
 * 纯 JS 路径：Blob/File 分片读取；其它输入直接更新。大文件不会整体读入内存。
 */
export async function sha256PureJs(input) {
  const hasher = new Sha256()
  if (isBlob(input)) {
    for (let offset = 0; offset < input.size; offset += FALLBACK_STREAM_STEP) {
      const slice = input.slice(offset, Math.min(offset + FALLBACK_STREAM_STEP, input.size))
      hasher.update(new Uint8Array(await slice.arrayBuffer()))
    }
    return hasher.digestHex()
  }
  hasher.update(await toBytes(input))
  return hasher.digestHex()
}

/**
 * 计算 SHA-256 十六进制摘要（小写）。
 * 支持 ArrayBuffer / Uint8Array / 其它 TypedArray / Blob / File。
 * 优先 crypto.subtle.digest('SHA-256')，不可用时回退纯 JS。
 */
export async function sha256Hex(input) {
  if (hasSubtle() && (!isBlob(input) || input.size <= SUBTLE_BLOB_LIMIT)) {
    try {
      const bytes = await toBytes(input)
      const digest = await crypto.subtle.digest('SHA-256', bytes)
      return toHex(new Uint8Array(digest))
    } catch {
      // 某些环境（非安全上下文等）subtle 存在但调用失败，回退纯 JS
    }
  }
  return sha256PureJs(input)
}

/**
 * 计算文件 SHA-256，增量纯 JS 分段读取，onProgress(percent)。
 * 保留既有签名供上传流程使用（大文件需要进度且不占内存）。
 */
export async function sha256File(file, onProgress) {
  const hasher = new Sha256()
  const step = FALLBACK_STREAM_STEP
  for (let offset = 0; offset < file.size; offset += step) {
    const slice = file.slice(offset, Math.min(offset + step, file.size))
    const buffer = await slice.arrayBuffer()
    hasher.update(new Uint8Array(buffer))
    if (onProgress) {
      onProgress(Math.min(99, Math.round(((offset + buffer.byteLength) / file.size) * 100)))
    }
  }
  if (onProgress) {
    onProgress(100)
  }
  return hasher.digestHex()
}

/** 小数据（分片）摘要：优先 WebCrypto，失败回退纯 JS。保留既有导出。 */
export async function sha256Blob(blob) {
  return sha256Hex(blob)
}
