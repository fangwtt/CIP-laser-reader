import { GlassActionButton, type GlassActionButtonProps } from '@/components/liquid-glass/glass-action-button'
import { toast } from '@/components/liquid-glass/glass-toast'
import { useSession } from '@/state/session'

/** 套用：写 A[7]=1（串行队列，与其他写入间隔 300ms）。每页固定位置。 */
export function ApplyButton({ size = 'md', className = '' }: { size?: GlassActionButtonProps['size']; className?: string }) {
  const { apply } = useSession()
  return (
    <GlassActionButton
      size={size}
      material="tinted"
      className={`bg-[#0EA5E9] text-white ${className}`}
      pendingLabel="套用中"
      successLabel="已套用"
      errorLabel="套用失败，重试"
      resetAfter={2000}
      onAction={async () => {
        const ok = await apply()
        if (!ok) throw new Error('套用失败')
      }}
      onActionError={() => toast.error('套用失败，请检查连接后重试')}
    >
      套用
    </GlassActionButton>
  )
}
