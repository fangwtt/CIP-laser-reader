// 系统设置页：激光数量（1~8）、IP/端口/连接模式、测试连接、使用者分级（读 A[8]）、
// 关于（版本 4.5）。保存写入桥接 saveSettings。

import { useEffect, useState } from 'react'
import { Info } from 'lucide-react'

import { GlassActionButton } from '@/components/liquid-glass/glass-action-button'
import { GlassButton } from '@/components/liquid-glass/glass-button'
import { GlassButtonGroup, GlassButtonGroupItem, GlassButtonGroupText } from '@/components/liquid-glass/glass-button-group'
import { GlassCard } from '@/components/liquid-glass/glass-card'
import { GlassInput } from '@/components/liquid-glass/glass-input'
import { GlassSelect } from '@/components/liquid-glass/glass-select'
import { toast } from '@/components/liquid-glass/glass-toast'
import type { ConnectMode } from '@/lib/bridge'
import { APP_VERSION, LASER_COUNT_MAX, USER_LEVEL_INDEX } from '@/lib/constants'
import { trimNum } from '@/lib/format'
import { useSession } from '@/state/session'

const MODE_OPTIONS = [
  { value: 'standard', label: '标准 UCMM' },
  { value: 'connected', label: '连接型 Forward Open' },
]

export function SettingsPage() {
  const { settings, status, updateSettings, connect, disconnect, readValue, laserTag, getValue } = useSession()
  const tagA = laserTag('A')
  const [host, setHost] = useState(settings.host)
  const [port, setPort] = useState(String(settings.port))
  const [mode, setMode] = useState<ConnectMode>(settings.mode)
  const [laserCount, setLaserCount] = useState(settings.laserCount)

  const userLevel = getValue(tagA, USER_LEVEL_INDEX)

  useEffect(() => {
    if (status !== 'connected') return
    void readValue(tagA, USER_LEVEL_INDEX)
  }, [status, tagA, readValue])

  const save = async () => {
    await updateSettings({ host, port: Number(port), mode, laserCount })
    toast.success('设置已保存', { description: `${host}:${port} · ${mode === 'standard' ? '标准 UCMM' : '连接型 Forward Open'}` })
  }

  const testConnect = async () => {
    await updateSettings({ host, port: Number(port), mode, laserCount })
    const ok = await connect()
    if (!ok) throw new Error('连接失败')
  }

  const levelName =
    userLevel === null
      ? '—'
      : userLevel === 0
        ? '操作员'
        : userLevel === 1
          ? '工程师'
          : userLevel === 2
            ? '管理员'
            : `未知(${trimNum(userLevel)})`

  return (
    <div className="grid gap-4 md:grid-cols-2">
      {/* 连接设置 */}
      <GlassCard className="relative flex flex-col gap-3 p-4">
        <h3 className="text-sm font-semibold text-[#1D1D1F]">连接设置</h3>

        <div className="flex flex-col gap-1.5">
          <span className="text-xs font-medium text-[#6E6E73]">IP 地址</span>
          <GlassInput value={host} onValueChange={(next) => setHost(String(next ?? ''))} aria-label="IP 地址" className="w-full" />
        </div>

        <div className="flex flex-col gap-1.5">
          <span className="text-xs font-medium text-[#6E6E73]">端口</span>
          <GlassInput value={port} onValueChange={(next) => setPort(String(next ?? ''))} inputMode="numeric" aria-label="端口" className="w-full" />
        </div>

        <GlassSelect
          label="连接模式"
          options={MODE_OPTIONS}
          value={mode}
          onValueChange={(v) => {
            if (v === 'standard' || v === 'connected') setMode(v)
          }}
          className="w-full"
        />

        <div className="flex flex-col gap-1.5">
          <span className="text-xs font-medium text-[#6E6E73]">激光数量（1~{LASER_COUNT_MAX}）</span>
          <div className="overflow-x-auto">
            <GlassButtonGroup size="sm" aria-label="激光数量" className="min-w-max">
              <GlassButtonGroupText>台数</GlassButtonGroupText>
              {Array.from({ length: LASER_COUNT_MAX }, (_, i) => {
                const n = i + 1
                const selected = laserCount === n
                return (
                  <GlassButtonGroupItem
                    key={n}
                    aria-pressed={selected}
                    className={selected ? 'bg-sky-100 text-[#0284C7]' : ''}
                    onClick={() => setLaserCount(n)}
                  >
                    {n}
                  </GlassButtonGroupItem>
                )
              })}
            </GlassButtonGroup>
          </div>
        </div>

        <div className="mt-2 flex flex-wrap items-center gap-2">
          <GlassActionButton size="md" pendingLabel="保存中" successLabel="已保存" errorLabel="失败，重试" resetAfter={1800} onAction={save}>
            保存设置
          </GlassActionButton>
          <GlassActionButton size="md" pendingLabel="连接中" successLabel="已连接" errorLabel="失败，重试" resetAfter={1800} onAction={testConnect}>
            测试连接
          </GlassActionButton>
          {status === 'connected' && (
            <GlassButton size="md" onClick={() => void disconnect()}>
              断开连接
            </GlassButton>
          )}
        </div>
        <p className="text-xs text-[#6E6E73]">连接为同步阻塞式，最长约 8s；保存写入桥接 saveSettings。</p>
      </GlassCard>

      {/* 使用者分级 */}
      <GlassCard className="relative p-4">
        <h3 className="text-sm font-semibold text-[#1D1D1F]">使用者分级</h3>
        <p className="mt-1 text-xs text-[#6E6E73]">
          {tagA}[{USER_LEVEL_INDEX}] · 0 操作员 / 1 工程师 / 2 管理员
        </p>
        <div className="mt-3 flex items-center gap-3">
          <span className="rounded-full bg-sky-100 px-4 py-1.5 text-sm font-semibold text-[#0284C7]">{levelName}</span>
          <GlassActionButton
            size="sm"
            pendingLabel="读取中"
            successLabel="已读取"
            errorLabel="失败，重试"
            resetAfter={1800}
            onAction={async () => {
              const v = await readValue(tagA, USER_LEVEL_INDEX)
              if (v === null) throw new Error('读取失败')
            }}
          >
            读取分级
          </GlassActionButton>
        </div>
        <p className="mt-3 text-xs text-[#6E6E73]">已连接时进入本页自动读取一次；更换激光后请手动刷新。</p>
      </GlassCard>

      {/* 关于 */}
      <GlassCard className="relative p-4 md:col-span-2">
        <div className="flex items-start gap-3">
          <span className="grid size-9 shrink-0 place-items-center rounded-full bg-sky-100 text-[#0284C7]">
            <Info className="size-4" />
          </span>
          <div>
            <h3 className="text-sm font-semibold text-[#1D1D1F]">关于</h3>
            <p className="mt-1 text-[13px] leading-6 text-[#6E6E73]">
              CIP 极耳通讯 · 版本 {APP_VERSION}
              <br />
              界面基于开源液态玻璃组件（liquid-glass，MIT，liquidglass.onemorethink.dev），需要 WebGL2 运行时。
              <br />
              通过 Android WebView 桥接（window.CipNative）与 CIP 激光设备通讯。
            </p>
          </div>
        </div>
      </GlassCard>
    </div>
  )
}
