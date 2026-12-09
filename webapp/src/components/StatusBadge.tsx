import { useSession, type ConnectionStatus } from '@/state/session'

const LOOK: Record<ConnectionStatus, string> = {
  disconnected: 'bg-slate-200/80 text-slate-600',
  connecting: 'bg-amber-100 text-amber-700',
  connected: 'bg-sky-100 text-sky-700',
  error: 'bg-red-100 text-red-700',
}

const DOT: Record<ConnectionStatus, string> = {
  disconnected: 'bg-slate-400',
  connecting: 'bg-amber-500',
  connected: 'bg-[#0EA5E9]',
  error: 'bg-red-500',
}

/** 顶部常驻连接状态徽章：未连接 / 连接中 / 已连接 / 错误。 */
export function StatusBadge() {
  const { status, statusText } = useSession()
  return (
    <span className={`inline-flex h-8 shrink-0 items-center gap-1.5 rounded-full px-3 text-xs font-semibold ${LOOK[status]}`}>
      <span className={`size-2 rounded-full ${DOT[status]} ${status === 'connecting' || status === 'connected' ? 'animate-pulse' : ''}`} />
      {statusText}
    </span>
  )
}
