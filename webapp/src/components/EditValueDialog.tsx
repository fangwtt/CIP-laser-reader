import { useState, type FormEvent } from 'react'
import { createInputController } from '@ui-sdk/react/input'

import { GlassButton } from '@/components/liquid-glass/glass-button'
import { GlassDialog, GlassDialogContent, GlassDialogDescription, GlassDialogFooter, GlassDialogTitle } from '@/components/liquid-glass/glass-dialog'
import { GlassInput } from '@/components/liquid-glass/glass-input'
import { fmt4, trimNum } from '@/lib/format'

export interface EditValueDialogProps {
  open: boolean
  onClose: () => void
  title: string
  address: string
  unit: string
  current: number | null
  /** 返回是否写入成功；成功后关闭弹窗。 */
  onConfirm: (value: number) => Promise<boolean>
}

/** 点字段弹出的玻璃编辑弹窗：名称 + 地址 + 当前值 + 输入框 + 取消/写入。 */
export function EditValueDialog({ open, onClose, title, address, unit, current, onConfirm }: EditValueDialogProps) {
  const [field] = useState(createInputController)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (busy) return
    const raw = String(field.getValue() ?? '').trim()
    const value = Number(raw)
    if (raw === '' || !Number.isFinite(value)) {
      setError('请输入有效数字')
      return
    }
    setBusy(true)
    setError('')
    const ok = await onConfirm(value)
    setBusy(false)
    if (ok) onClose()
  }

  return (
    <GlassDialog open={open} onOpenChange={(next) => {
      if (!next && !busy) onClose()
    }}>
      <GlassDialogContent>
        <GlassDialogTitle>{title}</GlassDialogTitle>
        <GlassDialogDescription>
          {address} · 当前值 {current === null ? '—' : fmt4(current)}{unit ? ` ${unit}` : ''}
        </GlassDialogDescription>
        <form onSubmit={(e) => void submit(e)} className="flex flex-col gap-3">
          <GlassInput
            controller={field}
            defaultValue={current === null ? '' : trimNum(current)}
            end={unit ? <span>{unit}</span> : undefined}
            inputMode="decimal"
            aria-label={title}
            className="w-full"
          />
          {error && <p className="text-xs font-medium text-red-600">{error}</p>}
          <GlassDialogFooter>
            <GlassButton size="md" type="button" onClick={onClose} disabled={busy}>
              取消
            </GlassButton>
            <GlassButton size="md" material="tinted" className="bg-[#0EA5E9] text-white" type="submit" disabled={busy}>
              {busy ? '写入中…' : '写入'}
            </GlassButton>
          </GlassDialogFooter>
        </form>
      </GlassDialogContent>
    </GlassDialog>
  )
}
