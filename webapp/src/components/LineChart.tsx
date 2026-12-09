// 自绘 SVG 折线图：功率%（左轴，固定 0–100）与流水线速度 m/min（右轴，自动量程）。
// 环形缓冲上限 180 点，浅蓝主题。

export interface ChartPoint {
  power: number
  speed: number
}

const W = 640
const H = 250
const PL = 44
const PR = 44
const PT = 14
const PB = 26
const INNER_W = W - PL - PR
const INNER_H = H - PT - PB

const POWER_COLOR = '#0284C7'
const SPEED_COLOR = '#0EA5E9'
const GRID_COLOR = '#E2E8F0'
const LABEL_COLOR = '#6E6E73'

function buildPath(values: number[], toY: (v: number) => number): string {
  return values
    .map((v, i) => {
      const x = values.length <= 1 ? PL + INNER_W / 2 : PL + (i / (values.length - 1)) * INNER_W
      return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${toY(v).toFixed(1)}`
    })
    .join(' ')
}

export function LineChart({ points }: { points: ChartPoint[] }) {
  const powers = points.map((p) => p.power)
  const speeds = points.map((p) => p.speed)
  const maxSpeed = Math.max(20, Math.ceil((Math.max(0, ...speeds) * 1.2) / 20) * 20)

  const yPower = (v: number) => PT + INNER_H - (Math.min(100, Math.max(0, v)) / 100) * INNER_H
  const ySpeed = (v: number) => PT + INNER_H - (Math.min(maxSpeed, Math.max(0, v)) / maxSpeed) * INNER_H

  const gridYs = [0, 0.25, 0.5, 0.75, 1].map((t) => PT + INNER_H * t)
  const gridXs = [0, 0.25, 0.5, 0.75, 1].map((t) => PL + INNER_W * t)
  const hasData = points.length >= 2

  const powerPath = buildPath(powers, yPower)
  const speedPath = buildPath(speeds, ySpeed)
  const last = points[points.length - 1]
  const lastX = points.length <= 1 ? PL + INNER_W / 2 : PL + INNER_W

  return (
    <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label="功率与流水线速度趋势曲线" className="h-auto w-full">
      <defs>
        <linearGradient id="cip-power-fill" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={POWER_COLOR} stopOpacity="0.14" />
          <stop offset="100%" stopColor={POWER_COLOR} stopOpacity="0" />
        </linearGradient>
        <linearGradient id="cip-speed-fill" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={SPEED_COLOR} stopOpacity="0.12" />
          <stop offset="100%" stopColor={SPEED_COLOR} stopOpacity="0" />
        </linearGradient>
      </defs>

      {/* 网格 */}
      {gridYs.map((y, i) => (
        <g key={`gy${i}`}>
          <line x1={PL} y1={y} x2={W - PR} y2={y} stroke={GRID_COLOR} strokeWidth={1} />
          <text x={PL - 6} y={y + 4} textAnchor="end" fontSize={12} fill={LABEL_COLOR}>
            {(100 - i * 25).toFixed(0)}
          </text>
          <text x={W - PR + 6} y={y + 4} textAnchor="start" fontSize={12} fill={SPEED_COLOR}>
            {(((maxSpeed / 4) * (4 - i)) / 1).toFixed(0)}
          </text>
        </g>
      ))}
      {gridXs.map((x, i) => (
        <line key={`gx${i}`} x1={x} y1={PT} x2={x} y2={PT + INNER_H} stroke={GRID_COLOR} strokeWidth={1} strokeDasharray={i === 0 || i === 4 ? undefined : '3 4'} />
      ))}

      {/* 轴单位 */}
      <text x={PL - 6} y={PT - 6} textAnchor="end" fontSize={12} fill={LABEL_COLOR}>%</text>
      <text x={W - PR + 6} y={PT - 6} textAnchor="start" fontSize={12} fill={SPEED_COLOR}>m/min</text>

      {hasData ? (
        <>
          <path d={`${powerPath} L${lastX.toFixed(1)},${(PT + INNER_H).toFixed(1)} L${PL},${PT + INNER_H} Z`} fill="url(#cip-power-fill)" stroke="none" />
          <path d={`${speedPath} L${lastX.toFixed(1)},${(PT + INNER_H).toFixed(1)} L${PL},${PT + INNER_H} Z`} fill="url(#cip-speed-fill)" stroke="none" />
          <path d={powerPath} fill="none" stroke={POWER_COLOR} strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" />
          <path d={speedPath} fill="none" stroke={SPEED_COLOR} strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" />
          {last && (
            <>
              <circle cx={lastX} cy={yPower(last.power)} r={3.5} fill={POWER_COLOR} stroke="#fff" strokeWidth={1.5} />
              <circle cx={lastX} cy={ySpeed(last.speed)} r={3.5} fill={SPEED_COLOR} stroke="#fff" strokeWidth={1.5} />
            </>
          )}
        </>
      ) : (
        <text x={W / 2} y={H / 2} textAnchor="middle" fontSize={14} fill={LABEL_COLOR}>
          暂无数据
        </text>
      )}
    </svg>
  )
}
