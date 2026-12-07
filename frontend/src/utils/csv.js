/**
 * 解析 CSV 文本为二维数组（RFC 4180 简化实现）。
 * 支持引号包裹字段（内含逗号、换行、转义双引号 ""）；CRLF 按 LF 处理；完全空白的行跳过。
 * 供在线编辑器的 CSV 表格实时预览使用。
 */
export function parseCsv(text) {
  if (typeof text !== 'string' || text === '') return []
  const rows = []
  let row = []
  let field = ''
  let inQuotes = false
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (inQuotes) {
      if (ch === '"') {
        if (text[i + 1] === '"') {
          field += '"'
          i++
        } else {
          inQuotes = false
        }
      } else {
        field += ch
      }
    } else if (ch === '"') {
      inQuotes = true
    } else if (ch === ',') {
      row.push(field)
      field = ''
    } else if (ch === '\n') {
      row.push(field)
      field = ''
      if (row.length > 1 || row[0] !== '') rows.push(row)
      row = []
    } else if (ch !== '\r') {
      field += ch
    }
  }
  if (field !== '' || row.length > 0) {
    row.push(field)
    if (row.length > 1 || row[0] !== '') rows.push(row)
  }
  return rows
}
