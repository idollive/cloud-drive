/**
 * 入场动画观察器：图标与图表进入视口后再触发 `.is-inview`，且只触发一次。
 * 这样长页面滚动到下方面板时仍有入场效果，同时刷新数据不会让已显示的图表重播。
 */
const SELECTOR = '.cd-icon-enter, .cd-chart-enter'
let started = false

function markInView(element) {
  element.classList.add('is-inview')
}

export function initIconEntrance() {
  if (started || typeof window === 'undefined') return
  started = true

  const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  if (reduceMotion) {
    document.querySelectorAll(SELECTOR).forEach(markInView)
    return
  }

  const observer = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          markInView(entry.target)
          observer.unobserve(entry.target)
        }
      })
    },
    { threshold: 0.15, rootMargin: '0px 0px -24px 0px' }
  )

  const observeWithin = (root) => {
    root.querySelectorAll(`${SELECTOR}:not(.is-inview)`).forEach((element) => observer.observe(element))
  }

  observeWithin(document)

  // 兜底：用户拖动滚动条直接跳到底部时，跳过的元素不会进入 IntersectionObserver 的视口。
  // 滚动后用 rAF 检查一次，凡是已经到达视口上方的元素直接标记为已入场，避免永久隐藏。
  let scheduled = false
  const revealScrolledPast = () => {
    if (scheduled) return
    scheduled = true
    requestAnimationFrame(() => {
      scheduled = false
      document.querySelectorAll(`${SELECTOR}:not(.is-inview)`).forEach((element) => {
        if (element.getBoundingClientRect().top < window.innerHeight) {
          markInView(element)
        }
      })
    })
  }
  window.addEventListener('scroll', revealScrolledPast, { passive: true })

  const mutation = new MutationObserver((mutations) => {
    mutations.forEach((mutation) => {
      mutation.addedNodes.forEach((node) => {
        if (node.nodeType !== Node.ELEMENT_NODE) return
        if (node.matches?.(SELECTOR) && !node.classList.contains('is-inview')) {
          observer.observe(node)
        }
        observeWithin(node)
      })
    })
  })
  mutation.observe(document.body, { childList: true, subtree: true })
}