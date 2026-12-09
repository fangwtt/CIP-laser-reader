// 极耳示意图（SVG 重绘）：两段式梯形（主体 + 防焊阶梯），13 个标注，
// 标签旁显示当前 C/D 参数组已读值（未读显示 —）。

import { trimNum } from '@/lib/format'

export interface TabDiagramProps {
  /** C/D 组 16 个槽位值；前 13 个对应示意图标注。 */
  values: (number | null)[]
}

const DIM = '#64748B'
const MAIN = '#0284C7'
const STEP = '#0EA5E9'
const INK = '#1D1D1F'
const AXIS = '#94A3B8'

const tick = (x: number, y: number) => (
  <g key={`t${x}-${y}`} stroke={DIM}>
    <line x1={x - 4} y1={y - 6} x2={x + 4} y2={y + 6} />
    <line x1={x - 4} y1={y + 6} x2={x + 4} y2={y - 6} />
  </g>
)

function DimH({ x1, x2, y, label, value, above, offset = 0 }: { x1: number; x2: number; y: number; label: string; value: string; above: boolean; offset?: number }) {
  const mid = (x1 + x2) / 2
  const textY = above ? y - 10 : y + 16
  return (
    <g>
      <line x1={x1} y1={y} x2={x2} y2={y} stroke={DIM} strokeWidth={1} />
      {tick(x1, y)}
      {tick(x2, y)}
      <text x={mid + offset} y={textY} textAnchor="middle" fontSize={12} fontWeight={600} fill={INK}>
        {label} <tspan fill={MAIN}>{value}</tspan>
      </text>
    </g>
  )
}

function DimV({ x, y1, y2, label, value, align, extX }: { x: number; y1: number; y2: number; label: string; value: string; align: 'left' | 'right'; extX: number }) {
  const mid = (y1 + y2) / 2
  return (
    <g>
      <line x1={x} y1={y1} x2={x} y2={y2} stroke={DIM} strokeWidth={1} />
      {tick(x, y1)}
      {tick(x, y2)}
      <line x1={x} y1={y1} x2={extX} y2={y1} stroke={DIM} strokeWidth={0.8} strokeDasharray="2 3" />
      <line x1={x} y1={y2} x2={extX} y2={y2} stroke={DIM} strokeWidth={0.8} strokeDasharray="2 3" />
      <text
        x={align === 'left' ? x + 8 : x - 8}
        y={mid + 4}
        textAnchor={align === 'left' ? 'start' : 'end'}
        fontSize={12}
        fontWeight={600}
        fill={INK}
      >
        {label} <tspan fill={MAIN}>{value}</tspan>
      </text>
    </g>
  )
}

function Corner({ cx, cy, tx, ty, anchor, label, value }: { cx: number; cy: number; tx: number; ty: number; anchor: 'start' | 'end'; label: string; value: string }) {
  return (
    <g>
      <circle cx={cx} cy={cy} r={2.5} fill={MAIN} />
      <line x1={cx} y1={cy} x2={tx} y2={ty} stroke={DIM} strokeWidth={1} />
      <text x={tx + (anchor === 'start' ? 5 : -5)} y={ty + 4} textAnchor={anchor} fontSize={12} fontWeight={600} fill={INK}>
        {label} <tspan fill={MAIN}>{value}</tspan>
      </text>
    </g>
  )
}

export function TabDiagram({ values }: TabDiagramProps) {
  const v = (slot: number) => (values[slot] === null || values[slot] === undefined ? '—' : trimNum(values[slot]))

  return (
    <svg viewBox="0 0 760 420" role="img" aria-label="极耳示意图（两段式梯形）" className="h-auto w-full">
      {/* 中心线 */}
      <line x1={380} y1={60} x2={380} y2={360} stroke={AXIS} strokeWidth={1} strokeDasharray="4 5" />

      {/* 主体梯形 */}
      <path d="M250,60 L510,60 L620,360 L140,360 Z" fill="#E0F2FE" fillOpacity={0.6} stroke={MAIN} strokeWidth={2} strokeLinejoin="round" />
      {/* 防焊阶梯 */}
      <path d="M340,170 L420,170 L470,230 L290,230 Z" fill="#BAE6FD" fillOpacity={0.6} stroke={STEP} strokeWidth={2} strokeLinejoin="round" />

      {/* 高度 H */}
      <DimV x={104} y1={60} y2={360} label="H" value={v(0)} align="left" extX={140} />
      {/* 顶部宽度 N / 底部宽度 M */}
      <DimH x1={250} x2={510} y={40} label="N" value={v(1)} above />
      <DimH x1={140} x2={620} y={386} label="M" value={v(2)} above={false} />
      {/* 阶梯：Hs / Ns / Ms1 / Ms2 */}
      <DimV x={500} y1={170} y2={230} label="Hs" value={v(7)} align="right" extX={470} />
      <DimH x1={340} x2={420} y={148} label="Ns" value={v(8)} above offset={8} />
      <DimH x1={290} x2={380} y={254} label="Ms1" value={v(9)} above={false} />
      <DimH x1={380} x2={470} y={254} label="Ms2" value={v(10)} above={false} />

      {/* 主体圆角：Rt1/Rt2/Rb1/Rb2 */}
      <Corner cx={250} cy={60} tx={220} ty={88} anchor="end" label="Rt1" value={v(3)} />
      <Corner cx={510} cy={60} tx={540} ty={88} anchor="start" label="Rt2" value={v(4)} />
      <Corner cx={140} cy={360} tx={112} ty={332} anchor="end" label="Rb1" value={v(5)} />
      <Corner cx={620} cy={360} tx={648} ty={332} anchor="start" label="Rb2" value={v(6)} />
      {/* 阶梯圆角：Rs1/Rs2 */}
      <Corner cx={340} cy={170} tx={308} ty={198} anchor="end" label="Rs1" value={v(11)} />
      <Corner cx={420} cy={170} tx={452} ty={198} anchor="start" label="Rs2" value={v(12)} />
    </svg>
  )
}
