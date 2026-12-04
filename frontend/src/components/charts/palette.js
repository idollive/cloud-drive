/**
 * 图表统一色阶：主色 teal 单色相渐变，避免多色相造成“颜色即类别”的误读。
 * 状态类图表（分享有效/到期/取消）才使用 warning / danger 语义色。
 */
export const TEAL_RAMP = [
  'var(--cd-chart-ramp-1)',
  'var(--cd-chart-ramp-2)',
  'var(--cd-chart-ramp-3)',
  'var(--cd-chart-ramp-4)',
  'var(--cd-chart-ramp-5)'
]

export const CHART_NEUTRAL = 'var(--cd-color-ink-muted)'
export const CHART_SUBTLE = 'var(--cd-color-border-strong)'

export const STATUS_COLORS = {
  active: 'var(--cd-color-primary)',
  expiring: 'var(--cd-color-warning)',
  expired: CHART_NEUTRAL,
  cancelled: CHART_SUBTLE,
  exhausted: 'var(--cd-color-danger)'
}

export function tealColor(index) {
  return TEAL_RAMP[index] || CHART_NEUTRAL
}