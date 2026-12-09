// 配方页：配方号 chips 1~10；载入配方 = 写 A[9]=n → 300ms → 写 A[7]=1；
// 保存当前为配方 = 写 A[10]=n → 300ms → 写 A[7]=1。确认弹窗写明两步序列。

import { useState } from 'react'
import { Download, Upload } from 'lucide-react'

import { ApplyButton } from '@/components/ApplyButton'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { GlassButton } from '@/components/liquid-glass/glass-button'
import { GlassButtonGroup, GlassButtonGroupItem, GlassButtonGroupText } from '@/components/liquid-glass/glass-button-group'
import { GlassCard } from '@/components/liquid-glass/glass-card'
import { toast } from '@/components/liquid-glass/glass-toast'
import { APPLY_INDEX, RECIPE_COUNT, RECIPE_LOAD_INDEX, RECIPE_SAVE_INDEX } from '@/lib/constants'
import { useSession } from '@/state/session'

type ConfirmKind = 'load' | 'save'

export function RecipePage() {
  const { write, laserTag } = useSession()
  const tagA = laserTag('A')
  const [recipe, setRecipe] = useState(1)
  const [confirm, setConfirm] = useState<ConfirmKind | null>(null)
  const [busy, setBusy] = useState(false)

  const runConfirm = async () => {
    if (!confirm) return
    setBusy(true)
    const reg = confirm === 'load' ? RECIPE_LOAD_INDEX : RECIPE_SAVE_INDEX
    const okFirst = await write(tagA, reg, recipe)
    // 写 A[7] 与上一步写入在串行队列中天然间隔 300ms
    const okApply = okFirst ? await write(tagA, APPLY_INDEX, 1) : false
    setBusy(false)
    if (okApply) {
      setConfirm(null)
      toast.success(confirm === 'load' ? `已载入配方 ${recipe}` : `已保存当前为配方 ${recipe}`, {
        description: `两步序列：写 ${tagA}[${reg}]=${recipe} → 300ms → 写 ${tagA}[7]=1`,
      })
    }
  }

  return (
    <div className="flex flex-col gap-4">
      <GlassCard className="relative p-4">
        <h3 className="text-sm font-semibold text-[#1D1D1F]">配方号</h3>
        <div className="mt-3 overflow-x-auto">
          <GlassButtonGroup size="md" aria-label="配方号" className="min-w-max">
            <GlassButtonGroupText>1~{RECIPE_COUNT}</GlassButtonGroupText>
            {Array.from({ length: RECIPE_COUNT }, (_, i) => {
              const n = i + 1
              const selected = recipe === n
              return (
                <GlassButtonGroupItem
                  key={n}
                  aria-pressed={selected}
                  className={selected ? 'bg-sky-100 text-[#0284C7]' : ''}
                  onClick={() => setRecipe(n)}
                >
                  {n}
                </GlassButtonGroupItem>
              )
            })}
          </GlassButtonGroup>
        </div>

        <div className="mt-4 flex flex-wrap items-center gap-2">
          <GlassButton icon={<Download />} iconPosition="start" onClick={() => setConfirm('load')}>
            载入配方
          </GlassButton>
          <GlassButton icon={<Upload />} iconPosition="start" onClick={() => setConfirm('save')}>
            保存当前为配方
          </GlassButton>
          <ApplyButton />
        </div>

        <p className="mt-3 text-xs text-[#6E6E73]">
          载入/保存均为两步序列：先写 {tagA}[9] / {tagA}[10]，等待 300ms 后再写 {tagA}[7]=1（套用）。
          配方地址按文档 A[9]/A[10]，映射待现场确认。
        </p>
      </GlassCard>

      <ConfirmDialog
        open={confirm !== null}
        onClose={() => setConfirm(null)}
        title={confirm === 'load' ? `载入配方 ${recipe}` : `保存当前为配方 ${recipe}`}
        description={
          <span>
            将按序执行两步序列：
            <br />① 写 {tagA}[{confirm === 'load' ? RECIPE_LOAD_INDEX : RECIPE_SAVE_INDEX}] = {recipe}
            <br />② 等待 300ms 后写 {tagA}[{APPLY_INDEX}] = 1（套用）
          </span>
        }
        confirmLabel={confirm === 'load' ? '确认载入' : '确认保存'}
        busy={busy}
        onConfirm={() => void runConfirm()}
      />
    </div>
  )
}
