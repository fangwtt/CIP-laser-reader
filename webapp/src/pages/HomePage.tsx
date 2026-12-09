// 首页：三张指标卡 + 趋势曲线 + 采集间隔。已连接时按间隔采样（A[421]/A[2]/A[0]），
// 断开时暂停并显示「未连接，暂停采集」。

import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { Activity, Gauge, WifiOff, Zap } from 'lucide-react'

import { ApplyButton } from '@/components/ApplyButton'
import { LineChart, type ChartPoint } from '@/components/LineChart'
import { GlassButtonGroup, GlassButtonGroupItem } from '@/components/liquid-glass/glass-button-group'
import { GlassCard } from '@/components/liquid-glass/glass-card'
import { FREQ_INDEX, POWER_INDEX, SAMPLE_INTERVALS, SAMPLE_INTERVAL_KEY, SPEED_INDEX } from '@/lib/constants'
import { fmt2 } from '@/lib/format'
import { useSession } from '@/state/session'

const RING_MAX = 180

function MetricCard({ icon, label, value, unit, addr }: { icon: ReactNode; label: string; value: number | null; unit: string; addr: string }) {
  return (
    <GlassCard className="relative p-4">
      <div className="flex items-center gap-2 text-[#6E6E73]">
        <span className="grid size-8 shrink-0 place-items-center rounded-full bg-sky-100 text-[#0284C7] [&_svg]:size-4">{icon}</span>
        <span className="text-[13px] font-medium">{label}</span>
      </div>
      <p className="mt-3 text-3xl font-bold tabular-nums text-[#1D1D1F]">
        {value === null ? '—' : fmt2(value)}
        {value !== null && <span className="ml-1.5 text-sm font-semibold text-[#6E6E73]">{unit}</span>}
      </p>
      <p className="mt-1 text-xs text-[#6E6E73]">{addr}</p>
    </GlassCard>
  )
}

export function HomePage() {
  const { status, readValue, laserTag } = useSession()
  const [interval, setInterval] = useState<number>(() => {
    const saved = Number(localStorage.getItem(SAMPLE_INTERVAL_KEY))
    return (SAMPLE_INTERVALS as readonly number[]).includes(saved) ? saved : 2
  })
  const [metrics, setMetrics] = useState<{ power: number | null; freq: number | null; speed: number | null }>({
    power: null,
    freq: null,
    speed: null,
  })
  const [points, setPoints] = useState<ChartPoint[]>([])
  const sampling = useRef(false)
  const tagA = laserTag('A')

  const tick = useCallback(async () => {
    if (sampling.current) return
    sampling.current = true
    try {
      const power = await readValue(tagA, POWER_INDEX)
      const freq = await readValue(tagA, FREQ_INDEX)
      const mmps = await readValue(tagA, SPEED_INDEX)
      const speed = mmps === null ? null : (mmps / 1000) * 60
      setMetrics({ power, freq, speed })
      if (power !== null && speed !== null) {
        setPoints((prev) => [...prev.slice(-(RING_MAX - 1)), { power, speed }])
      }
    } finally {
      sampling.current = false
    }
  }, [readValue, tagA])

  useEffect(() => {
    if (status !== 'connected') return
    void tick()
    const id = window.setInterval(() => {
      void tick()
    }, interval * 1000)
    return () => window.clearInterval(id)
  }, [status, interval, tick])

  const changeInterval = (v: number) => {
    setInterval(v)
    localStorage.setItem(SAMPLE_INTERVAL_KEY, String(v))
  }

  const last = points[points.length - 1]

  return (
    <div className="flex flex-col gap-4">
      {/* 采集间隔 + 套用 */}
      <GlassCard className="relative flex flex-wrap items-center gap-3 p-4">
        <span className="text-[13px] font-medium text-[#1D1D1F]">采集间隔</span>
        <GlassButtonGroup size="sm" aria-label="采集间隔">
          {SAMPLE_INTERVALS.map((v) => (
            <GlassButtonGroupItem key={v} aria-pressed={interval === v} className={interval === v ? 'bg-sky-100 text-[#0284C7]' : ''} onClick={() => changeInterval(v)}>
              {v}s
            </GlassButtonGroupItem>
          ))}
        </GlassButtonGroup>
        <span className="hidden text-xs text-[#6E6E73] md:inline">默认 2s，选择保存在本机</span>
        <div className="ml-auto">
          <ApplyButton />
        </div>
      </GlassCard>

      {/* 三张指标卡 */}
      <div className="grid gap-4 sm:grid-cols-3">
        <MetricCard icon={<Zap />} label="功率" value={metrics.power} unit="%" addr={`${tagA}[${POWER_INDEX}]`} />
        <MetricCard icon={<Activity />} label="频率" value={metrics.freq} unit="kHz" addr={`${tagA}[${FREQ_INDEX}]`} />
        <MetricCard icon={<Gauge />} label="流水线速度" value={metrics.speed} unit="m/min" addr={`${tagA}[${SPEED_INDEX}] mm/s`} />
      </div>

      {/* 曲线图 */}
      <GlassCard className="relative p-4">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
          <h3 className="text-sm font-semibold text-[#1D1D1F]">趋势曲线</h3>
          <span className="flex items-center gap-1.5 text-xs font-medium text-[#1D1D1F]">
            <span className="size-2.5 rounded-full bg-[#0284C7]" />
            功率%{last ? ` ${fmt2(last.power)}` : ''}
          </span>
          <span className="flex items-center gap-1.5 text-xs font-medium text-[#1D1D1F]">
            <span className="size-2.5 rounded-full bg-[#0EA5E9]" />
            流水线速度 m/min{last ? ` ${fmt2(last.speed)}` : ''}
          </span>
          <span className="ml-auto text-xs text-[#6E6E73]">环形缓冲 {RING_MAX} 点 · 已采 {points.length} 点</span>
        </div>
        <div className="mt-3">
          <LineChart points={points} />
        </div>
        {status !== 'connected' && (
          <div className="absolute inset-0 z-10 grid place-items-center rounded-[28px] bg-white/45">
            <p className="flex items-center gap-2 rounded-full bg-white/80 px-4 py-2 text-sm font-medium text-[#6E6E73] shadow-sm">
              <WifiOff className="size-4" />
              未连接，暂停采集
            </p>
          </div>
        )}
      </GlassCard>
    </div>
  )
}
