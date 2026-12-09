import { useState } from 'react'
import { Wifi, WifiOff } from 'lucide-react'

import { GlassButton } from '@/components/liquid-glass/glass-button'
import { useSession } from '@/state/session'

/** 顶栏连接 / 断开按钮（测试连接在系统设置页）。 */
export function ConnectButton() {
  const { status, connect, disconnect } = useSession()
  const [busy, setBusy] = useState(false)
  const connected = status === 'connected'
  const connecting = status === 'connecting'

  return (
    <GlassButton
      size="sm"
      icon={connected ? <WifiOff /> : <Wifi />}
      iconPosition="start"
      disabled={connecting || busy}
      className={connected ? 'text-[#0284C7]' : ''}
      onClick={() => {
        if (connected) {
          void disconnect()
          return
        }
        setBusy(true)
        void connect().finally(() => setBusy(false))
      }}
    >
      {connected ? '断开' : connecting || busy ? '连接中…' : '连接'}
    </GlassButton>
  )
}
