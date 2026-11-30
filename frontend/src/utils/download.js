/** 把 Blob 下载为本地文件；H1/H2 的 ZIP 流式响应使用。 */
export function saveBlob(blob, filename) {
  if (!(blob instanceof Blob)) return
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename || 'download'
  link.rel = 'noopener'
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

/**
 * 流式接口在业务失败时会返回 application/json；responseType=blob 下
 * axios 不会自动解包，这里读取并抛出统一错误，避免把 JSON 存成 zip。
 */
export async function ensureBlob(blob) {
  if (blob && blob.type && blob.type.includes('application/json')) {
    const body = JSON.parse(await blob.text())
    const error = new Error(body.message || '操作失败')
    error.code = body.code
    throw error
  }
  return blob
}