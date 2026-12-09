import type { ReactNode } from 'react'

import { GlassButton } from '@/components/liquid-glass/glass-button'
import { GlassDialog, GlassDialogContent, GlassDialogDescription, GlassDialogFooter, GlassDialogTitle } from '@/components/liquid-glass/glass-dialog'

export interface ConfirmDialogProps {
  open: boolean
  onClose: () => void
  title: string
  description: ReactNode
  confirmLabel: string
  busy?: boolean
  onConfirm: () => void
}

/** 玻璃确认弹窗（配方载入/保存等两步序列的确认文案）。 */
export function ConfirmDialog({ open, onClose, title, description, confirmLabel, busy = false, onConfirm }: ConfirmDialogProps) {
  return (
    <GlassDialog open={open} onOpenChange={(next) => {
      if (!next && !busy) onClose()
    }}>
      <GlassDialogContent>
        <GlassDialogTitle>{title}</GlassDialogTitle>
        <GlassDialogDescription>{description}</GlassDialogDescription>
        <GlassDialogFooter>
          <GlassButton size="md" type="button" onClick={onClose} disabled={busy}>
            取消
          </GlassButton>
          <GlassButton size="md" material="tinted" className="bg-[#0EA5E9] text-white" type="button" onClick={onConfirm} disabled={busy}>
            {busy ? '执行中…' : confirmLabel}
          </GlassButton>
        </GlassDialogFooter>
      </GlassDialogContent>
    </GlassDialog>
  )
}
