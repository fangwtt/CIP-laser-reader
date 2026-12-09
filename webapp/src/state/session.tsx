// 会话状态：连接、目录、值缓存、串行写入队列。
//
// 所有写入（含套用 A[7]）都进入同一条串行队列：逐个地址 await 执行，
// 每次写入完成后间隔 300ms 再执行下一条，保证「写 A[7] 与其他写入间隔 300ms」。

import { createContext, useCallback, useContext, useMemo, useReducer, useRef, useState, type ReactNode } from 'react'

import { toast } from '@/components/liquid-glass/glass-toast'
import { DEFAULT_SETTINGS, getBridge, type CatalogEntry, type CipSettings, type ReadResult } from '@/lib/bridge'
import { APPLY_INDEX, C_SLOT_COUNT, C_SLOT_LABELS } from '@/lib/constants'
import { sleep } from '@/lib/format'

export type ConnectionStatus = 'disconnected' | 'connecting' | 'connected' | 'error'

export interface SessionApi {
  status: ConnectionStatus
  statusText: string
  errorMsg: string
  settings: CipSettings
  catalog: CatalogEntry[]
  /** C/D 组目录（16 槽位，按槽位顺序；壳未返回时用内置回退）。 */
  cCatalog: CatalogEntry[]
  /** 写入队列中待执行的数量。 */
  pendingWrites: number
  /** 按当前激光拼 tag（"A" → "A1"）。非激光域（如 "C"）直接使用原值。 */
  laserTag: (base: string) => string
  getValue: (tag: string, index: number) => number | null
  connect: (opts?: Partial<CipSettings>) => Promise<boolean>
  disconnect: () => Promise<void>
  /** 套用：写 A[7]=1（走串行队列）。 */
  apply: () => Promise<boolean>
  read: (tag: string, index: number, count?: number) => Promise<ReadResult | null>
  readValue: (tag: string, index: number) => Promise<number | null>
  /** 串行写入单地址。 */
  write: (tag: string, index: number, value: number) => Promise<boolean>
  setLaser: (n: number) => void
  updateSettings: (patch: Partial<CipSettings>) => Promise<void>
}

const SessionContext = createContext<SessionApi | null>(null)

const STATUS_TEXT: Record<ConnectionStatus, string> = {
  disconnected: '未连接',
  connecting: '连接中',
  connected: '已连接',
  error: '错误',
}

/** 写回是否成功："ok" 前缀或 JSON {ok:true}。 */
function isOk(raw: string): boolean {
  const text = raw.trim()
  if (text === 'ok' || text.startsWith('ok')) return true
  try {
    const parsed = JSON.parse(text) as { ok?: unknown }
    return parsed.ok === true
  } catch {
    return false
  }
}

export function SessionProvider({ children }: { children: ReactNode }) {
  const { bridge, isMock } = useMemo(getBridge, [])
  const [status, setStatus] = useState<ConnectionStatus>('disconnected')
  const [errorMsg, setErrorMsg] = useState('')
  const [settings, setSettings] = useState<CipSettings>(() => {
    try {
      return { ...DEFAULT_SETTINGS, ...(JSON.parse(bridge.getSettings()) as Partial<CipSettings>) }
    } catch {
      return DEFAULT_SETTINGS
    }
  })
  const [catalog, setCatalog] = useState<CatalogEntry[]>([])
  const [pendingWrites, setPendingWrites] = useState(0)
  const valuesRef = useRef(new Map<string, number | null>())
  const [, bump] = useReducer((n: number) => n + 1, 0)
  const queueRef = useRef<Promise<unknown>>(Promise.resolve())

  const laserTag = useCallback((base: string) => `${base}${settings.laser}`, [settings.laser])

  const getValue = useCallback((tag: string, index: number): number | null => {
    const v = valuesRef.current.get(`${tag}|${index}`)
    return v === undefined ? null : v
  }, [])

  /** 串行队列：逐个执行，前一条无论成败都继续。 */
  const enqueue = useCallback(<T,>(fn: () => Promise<T>): Promise<T> => {
    setPendingWrites((n) => n + 1)
    const run = queueRef.current.then(fn, fn)
    queueRef.current = run.then(
      () => undefined,
      () => undefined,
    )
    return run.finally(() => setPendingWrites((n) => Math.max(0, n - 1)))
  }, [])

  /** 单次写入（不排队）：writeTag(valuesJson) 同步调用 + 尾部 300ms 间隔。 */
  const doWrite = useCallback(
    async (tag: string, index: number, value: number): Promise<boolean> => {
      const key = `${tag}|${index}`
      try {
        if (isMock) await sleep(50)
        const raw = bridge.writeTag(tag, index, JSON.stringify([value]))
        if (!isOk(raw)) throw new Error(raw || '写入失败')
        valuesRef.current.set(key, value)
        bump()
        return true
      } catch (err) {
        toast.error('写入失败', { description: `${tag}[${index}]：${err instanceof Error ? err.message : String(err)}` })
        return false
      } finally {
        await sleep(300) // 与下一次写入（含 A[7]）间隔 300ms
      }
    },
    [bridge, isMock],
  )

  const write = useCallback(
    (tag: string, index: number, value: number) => enqueue(() => doWrite(tag, index, value)),
    [enqueue, doWrite],
  )

  const apply = useCallback(() => write(laserTag('A'), APPLY_INDEX, 1), [write, laserTag])

  const read = useCallback(
    async (tag: string, index: number, count = 1): Promise<ReadResult | null> => {
      try {
        if (isMock) await sleep(40)
        const raw = bridge.readTag(tag, index, count)
        const parsed = JSON.parse(raw) as ReadResult
        if (parsed && parsed.ok === true && Array.isArray(parsed.values)) {
          parsed.values.forEach((v, i) => {
            valuesRef.current.set(`${tag}|${index + i}`, typeof v === 'number' ? v : null)
          })
          bump()
        }
        return parsed
      } catch {
        return null
      }
    },
    [bridge, isMock],
  )

  const readValue = useCallback(
    async (tag: string, index: number): Promise<number | null> => {
      const result = await read(tag, index, 1)
      if (!result || result.ok !== true) return null
      const v = result.values?.[0]
      return typeof v === 'number' ? v : null
    },
    [read],
  )

  const connect = useCallback(
    async (opts?: Partial<CipSettings>): Promise<boolean> => {
      const target = { ...settings, ...opts }
      setStatus('connecting')
      setErrorMsg('')
      try {
        if (isMock) await sleep(450) // 模拟同步阻塞
        const res = bridge.connect(target.host, target.port, target.mode)
        if (!isOk(res)) throw new Error(res || '连接失败')
        setStatus('connected')
        try {
          const payload = JSON.parse(bridge.getCatalog()) as { entries?: CatalogEntry[] }
          setCatalog(Array.isArray(payload.entries) ? payload.entries : [])
        } catch {
          setCatalog([])
        }
        toast.success('已连接', { description: `${target.host}:${target.port}` })
        return true
      } catch (err) {
        const msg = err instanceof Error ? err.message : String(err)
        setStatus('error')
        setErrorMsg(msg)
        toast.error('连接失败', { description: msg })
        return false
      }
    },
    [bridge, isMock, settings],
  )

  const disconnect = useCallback(async () => {
    try {
      bridge.disconnect()
    } catch {
      // 断开失败不阻塞状态切换
    }
    setStatus('disconnected')
  }, [bridge])

  const setLaser = useCallback(
    (n: number) => {
      const laser = Math.min(settings.laserCount, Math.max(1, Math.round(n)))
      const next = { ...settings, laser }
      setSettings(next)
      try {
        bridge.saveSettings(JSON.stringify(next))
      } catch {
        // 保存失败不阻塞切换
      }
    },
    [bridge, settings],
  )

  const updateSettings = useCallback(
    async (patch: Partial<CipSettings>): Promise<void> => {
      const next: CipSettings = {
        ...settings,
        ...patch,
        host: String(patch.host ?? settings.host ?? '').trim(),
        port: Number(patch.port ?? settings.port) || 44818,
        laserCount: Math.min(8, Math.max(1, Math.round(Number(patch.laserCount ?? settings.laserCount) || 1))),
      }
      next.laser = Math.min(next.laserCount, Math.max(1, Math.round(Number(patch.laser ?? settings.laser) || 1)))
      setSettings(next)
      try {
        const res = bridge.saveSettings(JSON.stringify(next))
        if (!isOk(res)) throw new Error(res || '保存失败')
      } catch (err) {
        toast.error('保存设置失败', { description: err instanceof Error ? err.message : String(err) })
      }
    },
    [bridge, settings],
  )

  const cCatalog = useMemo<CatalogEntry[]>(() => {
    const found = catalog
      .filter((e) => {
        const tb = (e.tagBase ?? '').toUpperCase()
        const sec = (e.section ?? '').toLowerCase()
        const grp = (e.group ?? '').toLowerCase()
        return tb === 'C' || sec.includes('c') || grp === 'c' || grp === 'group_c'
      })
      .sort((a, b) => a.index - b.index)
    if (found.length >= C_SLOT_COUNT) return found.slice(0, C_SLOT_COUNT)
    return C_SLOT_LABELS.map((s, i) => ({
      id: `fallback_c:${i}`,
      name: s.name,
      section: 'group_c',
      index: i,
      unit: 'mm',
      group: 'c',
      tagBase: 'C',
      laserScoped: false,
      defined: true,
    }))
  }, [catalog])

  const api = useMemo<SessionApi>(
    () => ({
      status,
      statusText: STATUS_TEXT[status],
      errorMsg,
      settings,
      catalog,
      cCatalog,
      pendingWrites,
      laserTag,
      getValue,
      connect,
      disconnect,
      apply,
      read,
      readValue,
      write,
      setLaser,
      updateSettings,
    }),
    [status, errorMsg, settings, catalog, cCatalog, pendingWrites, laserTag, getValue, connect, disconnect, apply, read, readValue, write, setLaser, updateSettings],
  )

  return <SessionContext.Provider value={api}>{children}</SessionContext.Provider>
}

export function useSession(): SessionApi {
  const ctx = useContext(SessionContext)
  if (!ctx) throw new Error('useSession 必须在 SessionProvider 内使用')
  return ctx
}
