export function formatSize(bytes) {
  if (bytes === null || bytes === undefined) return '-'
  if (bytes === 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let index = 0
  let value = bytes
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index += 1
  }
  return value.toFixed(index === 0 ? 0 : 1) + ' ' + units[index]
}

export function formatTime(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 19)
}

// ---- HTML 源码排版格式化（用于 md-editor 的 htmlPreview 展示）----
// 只在块级标签边界插入换行与缩进；inline 流、pre/textarea/script/style
// 内部、属性与文本内容一字不改，因此渲染结果与原 HTML 完全一致。
const HTML_BLOCK_TAGS = new Set([
  'address', 'article', 'aside', 'blockquote', 'details', 'summary', 'dialog',
  'dd', 'div', 'dl', 'dt', 'fieldset', 'figcaption', 'figure', 'footer', 'form',
  'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'header', 'hgroup', 'hr', 'li', 'main',
  'nav', 'ol', 'p', 'section', 'table', 'tbody', 'thead', 'tfoot', 'tr', 'td', 'th',
  'ul', 'video', 'audio', 'canvas', 'iframe', 'template'
])
const HTML_RAW_TEXT_TAGS = new Set(['pre', 'textarea', 'script', 'style'])

export function formatHtmlSource(html) {
  if (typeof html !== 'string' || html === '') return html
  const lower = html.toLowerCase()
  const n = html.length
  let out = ''
  let depth = 0
  // 每层未闭合块级元素的当前行是否已有内容（决定结束标签是否跟随内容同行）
  const lineHasContent = []
  let i = 0

  const pad = () => '  '.repeat(Math.max(0, depth))
  const newline = () => {
    if (out !== '') out += '\n'
    out += pad()
  }
  const lineOpen = () => out !== '' && !out.endsWith('\n')
  const markContent = () => {
    if (lineHasContent.length) lineHasContent[lineHasContent.length - 1] = true
  }
  // 从 start（指向 '<'）找到标签结束 '>'，跳过属性引号内的 '>'
  const findTagEnd = (start) => {
    let quote = ''
    for (let j = start + 1; j < n; j++) {
      const c = html[j]
      if (quote) {
        if (c === quote) quote = ''
      } else if (c === '"' || c === "'") {
        quote = c
      } else if (c === '>') {
        return j
      }
    }
    return -1
  }

  while (i < n) {
    if (html[i] !== '<') {
      // 文本节点
      const next = html.indexOf('<', i)
      const end = next === -1 ? n : next
      const text = html.slice(i, end)
      i = end
      if (text.trim() === '') {
        // 纯空白：仅当当前行已有 inline 内容时保留（是内容的一部分），块级之间丢弃
        if (lineHasContent.length && lineHasContent[lineHasContent.length - 1]) out += text
      } else {
        if (!lineOpen()) newline()
        markContent()
        out += text
      }
      continue
    }
    // 注释：行未开始则独占一行，行内则跟随当前行（不产生渲染差异）
    if (lower.startsWith('<!--', i)) {
      const end = lower.indexOf('-->', i)
      if (end === -1) {
        out += html.slice(i)
        break
      }
      if (!lineOpen()) newline()
      out += html.slice(i, end + 3)
      i = end + 3
      continue
    }
    // <!doctype> 等声明：原样输出
    if (html[i + 1] === '!') {
      const end = html.indexOf('>', i)
      if (end === -1) {
        out += html.slice(i)
        break
      }
      if (!lineOpen()) newline()
      out += html.slice(i, end + 1)
      i = end + 1
      continue
    }
    // 结束标签
    if (html[i + 1] === '/') {
      const end = html.indexOf('>', i)
      if (end === -1) {
        out += html.slice(i)
        break
      }
      const tag = lower.slice(i + 2, end).trim()
      if (HTML_BLOCK_TAGS.has(tag)) {
        depth = Math.max(0, depth - 1)
        const hasContent = lineHasContent.pop() === true
        if (!(hasContent && lineOpen())) newline()
        out += html.slice(i, end + 1)
      } else {
        out += html.slice(i, end + 1)
      }
      i = end + 1
      continue
    }
    // 开始标签 / 自闭合标签
    const end = findTagEnd(i)
    if (end === -1) {
      out += html.slice(i)
      break
    }
    const inner = html.slice(i + 1, end)
    const tagMatch = inner.match(/^([a-zA-Z][a-zA-Z0-9-]*)/)
    const tag = tagMatch ? tagMatch[1].toLowerCase() : ''
    const selfClosing = /\/\s*$/.test(inner)

    if (!selfClosing && HTML_RAW_TEXT_TAGS.has(tag)) {
      // raw text 元素：内容原样输出，不做任何格式化
      newline()
      out += html.slice(i, end + 1)
      const closeIdx = lower.indexOf('</' + tag, end + 1)
      if (closeIdx === -1) {
        out += html.slice(end + 1)
        break
      }
      out += html.slice(end + 1, closeIdx)
      const closeEnd = html.indexOf('>', closeIdx)
      // 结束标签紧跟内容输出：pre 内部不能插入任何空白，否则渲染内容会变
      out += html.slice(closeIdx, closeEnd + 1)
      i = closeEnd + 1
      continue
    }

    if (HTML_BLOCK_TAGS.has(tag)) {
      // 空块级元素 <tag></tag> 保持同一行
      const rest = html.slice(end + 1)
      const isEmpty = !selfClosing && new RegExp(`^\\s*</${tag}\\s*>`, 'i').test(rest)
      newline()
      out += html.slice(i, end + 1)
      if (isEmpty) {
        const m = rest.match(new RegExp(`^\\s*(</${tag}\\s*>)`, 'i'))
        out += m[1]
        i = end + 1 + m[0].length
      } else {
        if (!selfClosing) {
          depth += 1
          lineHasContent.push(false)
        }
        i = end + 1
      }
      continue
    }

    // inline 标签：跟随当前行，不换行
    if (!lineOpen()) newline()
    markContent()
    out += html.slice(i, end + 1)
    i = end + 1
  }
  return out
}
