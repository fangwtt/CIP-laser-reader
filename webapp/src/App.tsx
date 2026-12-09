// CIP 极耳通讯 —— 应用骨架：
// 顶部常驻（连接状态徽章 + 当前激光 chips + 连接/断开 + 套用），
// 底部五个页签（GlassTabs：首页 / 激光参数 / 极耳极片 / 配方 / 系统设置）。

import { useState } from 'react'
import { FlaskConical, Home, Ruler, Settings as SettingsIcon, SlidersHorizontal } from 'lucide-react'

import { ApplyButton } from '@/components/ApplyButton'
import { ConnectButton } from '@/components/ConnectButton'
import { LaserChips } from '@/components/LaserChips'
import { StatusBadge } from '@/components/StatusBadge'
import { GlassBadge } from '@/components/liquid-glass/glass-badge'
import { GlassTabs, type GlassTabOption } from '@/components/liquid-glass/glass-tabs'
import { GlassToaster } from '@/components/liquid-glass/glass-toast'
import { HomePage } from '@/pages/HomePage'
import { LaserParamsPage } from '@/pages/LaserParamsPage'
import { RecipePage } from '@/pages/RecipePage'
import { SettingsPage } from '@/pages/SettingsPage'
import { TabParamsPage } from '@/pages/TabParamsPage'
import { SessionProvider } from '@/state/session'

type TabId = 'home' | 'laser' | 'tab' | 'recipe' | 'settings'

const TABS: GlassTabOption<TabId>[] = [
  { value: 'home', label: '首页', icon: <Home /> },
  { value: 'laser', label: '激光参数', icon: <SlidersHorizontal /> },
  { value: 'tab', label: '极耳极片', icon: <Ruler /> },
  { value: 'recipe', label: '配方', icon: <FlaskConical /> },
  { value: 'settings', label: '设置', icon: <SettingsIcon /> },
]

function Shell() {
  const [tab, setTab] = useState<TabId>('home')

  return (
    <div className="min-h-dvh text-[#1D1D1F]">
      <GlassToaster title="通知" labels={{ less: '收起', clear: '清空' }} />

      {/* 顶部常驻 */}
      <header className="sticky top-0 z-30 border-b border-sky-100/70 bg-white/55 backdrop-blur-md">
        <div className="mx-auto flex w-full max-w-6xl items-center gap-2 px-3 py-2.5 md:gap-3 md:px-6">
          <div className="hidden shrink-0 lg:block">
            <GlassBadge>CIP 极耳通讯</GlassBadge>
          </div>
          <StatusBadge />
          <span aria-hidden className="mx-0.5 h-6 w-px shrink-0 bg-slate-200" />
          <LaserChips />
          <div className="ml-auto flex shrink-0 items-center gap-2">
            <ConnectButton />
            <ApplyButton />
          </div>
        </div>
      </header>

      {/* 页面 */}
      <main className="mx-auto w-full max-w-6xl px-3 pt-4 pb-28 md:px-6">
        {tab === 'home' && <HomePage />}
        {tab === 'laser' && <LaserParamsPage />}
        {tab === 'tab' && <TabParamsPage />}
        {tab === 'recipe' && <RecipePage />}
        {tab === 'settings' && <SettingsPage />}
      </main>

      {/* 底部五页签 */}
      <nav className="fixed inset-x-0 bottom-0 z-30 border-t border-sky-100/70 bg-white/60 px-2 pt-2 pb-[max(env(safe-area-inset-bottom),8px)] backdrop-blur-md">
        <div className="mx-auto flex w-full max-w-6xl justify-center">
          <GlassTabs options={TABS} value={tab} onValueChange={setTab} aria-label="主导航" size="lg" />
        </div>
      </nav>
    </div>
  )
}

export default function App() {
  return (
    <SessionProvider>
      <Shell />
    </SessionProvider>
  )
}
