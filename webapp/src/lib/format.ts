// 数值格式化与小工具。

export const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms))

/** 恰好 4 位小数；空值显示 —。 */
export function fmt4(v: number | null | undefined): string {
  return v === null || v === undefined ? '—' : v.toFixed(4)
}

/** 恰好 2 位小数；空值显示 —。 */
export function fmt2(v: number | null | undefined): string {
  return v === null || v === undefined ? '—' : v.toFixed(2)
}

/** 最多 4 位小数并去掉末尾多余的 0（示意图标签、紧凑场景）。 */
export function trimNum(v: number | null | undefined): string {
  if (v === null || v === undefined) return '—'
  return v.toFixed(4).replace(/0+$/, '').replace(/\.$/, '')
}
