// 极耳极片参数页：
// - 顶部极耳示意图（两段式梯形，13 个标注显示当前 C/D 组值）+ C/D 组 1~100 选择
//   （读 C[(g-1)*16..] 16 项，按 catalog 槽位顺序对应 13+3 个名称）。
// - 极片总长度 A[276]（mm，4 位小数，可编辑）。
// - L1~L140 表格（每页 20 行分页）：长度（A[45..144]/A[150..189]）、各段使用参数
//   （A[283..382]/A[190..229]）、段数（A[255] 表头共用显示）、行尾「写」。
// - 操作条：读取本页 / 批量读取 / 写入本页 / 批量写入 / 套用；批量勾选上限 100。

import { useCallback, useEffect, useMemo, useState } from 'react'
import { ChevronLeft, ChevronRight } from 'lucide-react'

import { ApplyButton } from '@/components/ApplyButton'
import { TabDiagram } from '@/components/TabDiagram'
import { GlassActionButton } from '@/components/liquid-glass/glass-action-button'
import { GlassButton } from '@/components/liquid-glass/glass-button'
import { GlassCard } from '@/components/liquid-glass/glass-card'
import { GlassInput } from '@/components/liquid-glass/glass-input'
import { GlassSelect } from '@/components/liquid-glass/glass-select'
import { toast } from '@/components/liquid-glass/glass-toast'
import {
  C_GROUP_MAX,
  C_SLOT_COUNT,
  MAX_BATCH_SELECT,
  PAGE_SIZE,
  ROW_COUNT,
  SEGMENT_INDEX,
  TOTAL_LENGTH_INDEX,
  rowLengthIndex,
  rowParamIndex,
} from '@/lib/constants'
import { trimNum } from '@/lib/format'
import { useSession } from '@/state/session'

const TOTAL_PAGES = Math.ceil(ROW_COUNT / PAGE_SIZE)

const CELL_INPUT =
  'h-8 w-24 rounded-lg border border-slate-200 bg-white/85 px-2 text-[13px] tabular-nums text-[#1D1D1F] outline-none transition-colors focus:border-[#0EA5E9]'

export function TabParamsPage() {
  const { status, read, readValue, write, laserTag, getValue, cCatalog } = useSession()
  const tagA = laserTag('A')

  const [group, setGroup] = useState(1)
  const [cValues, setCValues] = useState<(number | null)[]>(Array(C_SLOT_COUNT).fill(null))
  const [totalInput, setTotalInput] = useState('')
  const [dirtyRows, setDirtyRows] = useState<ReadonlyMap<number, { len?: number; param?: number }>>(new Map())
  const [selected, setSelected] = useState<ReadonlySet<number>>(new Set())
  const [page, setPage] = useState(0)

  const totalCached = getValue(tagA, TOTAL_LENGTH_INDEX)
  const segment = getValue(tagA, SEGMENT_INDEX)

  const groupOptions = useMemo(
    () => Array.from({ length: C_GROUP_MAX }, (_, i) => ({ value: String(i + 1), label: `组 ${i + 1}` })),
    [],
  )

  // ---- C/D 组 ----

  const readGroup = useCallback(
    async (g: number, silent = false): Promise<boolean> => {
      const result = await read('C', (g - 1) * C_SLOT_COUNT, C_SLOT_COUNT)
      if (result && result.ok && Array.isArray(result.values)) {
        setCValues(Array.from({ length: C_SLOT_COUNT }, (_, i) => (typeof result.values?.[i] === 'number' ? (result.values as number[])[i] : null)))
        if (!silent) toast.success('已读取 C/D 组', { description: `组 ${g}，共 ${C_SLOT_COUNT} 项` })
        return true
      }
      if (!silent) toast.error('读取 C/D 组失败', { description: `组 ${g}` })
      return false
    },
    [read],
  )

  useEffect(() => {
    if (status !== 'connected') return
    void readGroup(group)
  }, [group, status, readGroup])

  // 极片总长度输入跟随缓存（读取后刷新）
  useEffect(() => {
    setTotalInput(totalCached === null ? '' : trimNum(totalCached))
  }, [totalCached])

  // ---- 表格行 ----

  const currentRows = useMemo(() => {
    const start = page * PAGE_SIZE
    return Array.from({ length: PAGE_SIZE }, (_, i) => start + i + 1).filter((r) => r <= ROW_COUNT)
  }, [page])

  const rowText = (r: number, kind: 'len' | 'param'): string => {
    const d = dirtyRows.get(r)
    const dirty = d?.[kind]
    if (dirty !== undefined) return trimNum(dirty)
    const cached = getValue(tagA, kind === 'len' ? rowLengthIndex(r) : rowParamIndex(r))
    return cached === null ? '' : trimNum(cached)
  }

  const onCellChange = (r: number, kind: 'len' | 'param', text: string) => {
    setDirtyRows((prev) => {
      const next = new Map(prev)
      const cur = { ...(next.get(r) ?? {}) }
      if (text.trim() === '') {
        delete cur[kind]
      } else {
        const v = Number(text)
        if (Number.isFinite(v)) cur[kind] = v
      }
      if (cur.len === undefined && cur.param === undefined) next.delete(r)
      else next.set(r, cur)
      return next
    })
  }

  const writeRow = async (r: number): Promise<boolean> => {
    const d = dirtyRows.get(r)
    if (!d) return false
    let ok = true
    if (d.len !== undefined) ok = (await write(tagA, rowLengthIndex(r), d.len)) && ok
    if (d.param !== undefined) ok = (await write(tagA, rowParamIndex(r), d.param)) && ok
    if (ok) {
      setDirtyRows((prev) => {
        const next = new Map(prev)
        next.delete(r)
        return next
      })
    }
    return ok
  }

  const toggleSelect = (r: number) => {
    if (selected.has(r)) {
      setSelected((prev) => {
        const next = new Set(prev)
        next.delete(r)
        return next
      })
    } else if (selected.size >= MAX_BATCH_SELECT) {
      toast(`批量勾选上限 ${MAX_BATCH_SELECT} 行`)
    } else {
      setSelected((prev) => {
        const next = new Set(prev)
        next.add(r)
        return next
      })
    }
  }

  // ---- 操作 ----

  const readPage = async () => {
    const list = currentRows
    let okCount = 0
    for (const r of list) {
      if ((await readValue(tagA, rowLengthIndex(r))) !== null) okCount++
      if ((await readValue(tagA, rowParamIndex(r))) !== null) okCount++
    }
    if ((await readValue(tagA, SEGMENT_INDEX)) !== null) okCount++
    if ((await readValue(tagA, TOTAL_LENGTH_INDEX)) !== null) okCount++
    toast.success('读取本页完成', { description: `L${list[0]}~L${list[list.length - 1]} · 成功 ${okCount}/${list.length * 2 + 2} 项` })
  }

  const batchRead = async () => {
    const list = selected.size > 0 ? [...selected].sort((a, b) => a - b) : Array.from({ length: ROW_COUNT }, (_, i) => i + 1)
    let okCount = 0
    for (const r of list) {
      if ((await readValue(tagA, rowLengthIndex(r))) !== null) okCount++
      if ((await readValue(tagA, rowParamIndex(r))) !== null) okCount++
    }
    if ((await readValue(tagA, SEGMENT_INDEX)) !== null) okCount++
    toast.success('批量读取完成', { description: `${selected.size > 0 ? `已选 ${list.length} 行` : `全部 ${list.length} 行`} · 成功 ${okCount}/${list.length * 2 + 1} 项` })
  }

  const writePage = async () => {
    const list = currentRows.filter((r) => dirtyRows.has(r))
    if (list.length === 0) {
      toast('本页没有需要写入的修改')
      return
    }
    let okCount = 0
    for (const r of list) if (await writeRow(r)) okCount++
    toast.success('写入本页完成', { description: `成功 ${okCount}/${list.length} 行（未自动套用）` })
  }

  const batchWrite = async () => {
    const pool = selected.size > 0 ? [...selected] : [...dirtyRows.keys()]
    const list = pool.filter((r) => dirtyRows.has(r)).sort((a, b) => a - b)
    if (list.length === 0) {
      toast('没有需要写入的修改')
      return
    }
    let okCount = 0
    for (const r of list) if (await writeRow(r)) okCount++
    toast.success('批量写入完成', { description: `成功 ${okCount}/${list.length} 行（未自动套用）` })
  }

  const writeTotal = async () => {
    const v = Number(totalInput)
    if (totalInput.trim() === '' || !Number.isFinite(v)) {
      toast('请输入有效的极片总长度')
      throw new Error('invalid length')
    }
    const ok = await write(tagA, TOTAL_LENGTH_INDEX, v)
    if (!ok) throw new Error('write failed')
    toast.success('极片总长度已写入', { description: `${v} mm（未自动套用）` })
  }

  const nameOf = (i: number) => cCatalog[i]?.name ?? `C 槽位 ${i}`

  return (
    <div className="flex flex-col gap-4">
      <div className="grid gap-4 lg:grid-cols-[1.15fr_1fr]">
        {/* 极耳示意图 */}
        <GlassCard className="relative p-4">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="text-sm font-semibold text-[#1D1D1F]">极耳示意图</h3>
            <GlassSelect
              label="C/D 参数组"
              options={groupOptions}
              value={String(group)}
              onValueChange={(v) => {
                const n = Number(v)
                if (v !== null && Number.isFinite(n) && n >= 1 && n <= C_GROUP_MAX) setGroup(n)
              }}
              className="w-40"
            />
            <GlassButton size="sm" icon={<ChevronLeft />} iconPosition="start" disabled={group <= 1} onClick={() => setGroup((g) => Math.max(1, g - 1))}>
              上一组
            </GlassButton>
            <GlassButton size="sm" icon={<ChevronRight />} iconPosition="end" disabled={group >= C_GROUP_MAX} onClick={() => setGroup((g) => Math.min(C_GROUP_MAX, g + 1))}>
              下一组
            </GlassButton>
            <GlassActionButton size="sm" pendingLabel="读取中" successLabel="已读取" resetAfter={1800} onAction={() => readGroup(group)}>
              读取 C/D 组
            </GlassActionButton>
          </div>
          <div className="mt-3">
            <TabDiagram values={cValues} />
          </div>
          <p className="mt-2 text-xs text-[#6E6E73]">标签值为当前 C/D 组 {group} 已读值（未读显示 —）</p>
        </GlassCard>

        <div className="flex flex-col gap-4">
          {/* 极片总长度 */}
          <GlassCard className="relative p-4">
            <h3 className="text-sm font-semibold text-[#1D1D1F]">极片总长度</h3>
            <p className="mt-1 text-xs text-[#6E6E73]">{tagA}[{TOTAL_LENGTH_INDEX}] · mm · 4 位小数</p>
            <div className="mt-3 flex flex-wrap items-center gap-2">
              <GlassInput
                value={totalInput}
                onValueChange={(next) => setTotalInput(String(next ?? ''))}
                end={<span>mm</span>}
                inputMode="decimal"
                aria-label="极片总长度"
                className="w-48"
              />
              <GlassActionButton
                size="md"
                pendingLabel="写入中"
                successLabel="已写入"
                errorLabel="失败，重试"
                resetAfter={1800}
                onAction={writeTotal}
              >
                写入
              </GlassActionButton>
            </div>
          </GlassCard>

          {/* C/D 组 16 项 */}
          <GlassCard className="relative p-4">
            <h3 className="text-sm font-semibold text-[#1D1D1F]">C/D 组 {group} 参数值</h3>
            <div className="mt-2 grid gap-1.5 sm:grid-cols-2">
              {Array.from({ length: C_SLOT_COUNT }, (_, i) => (
                <div key={i} className="flex items-center justify-between gap-2 rounded-xl bg-sky-50/60 px-2.5 py-1.5">
                  <span className="truncate text-xs text-[#6E6E73]">{nameOf(i)}</span>
                  <span className="text-[13px] font-semibold tabular-nums text-[#0284C7]">{cValues[i] === null ? '—' : trimNum(cValues[i])}</span>
                </div>
              ))}
            </div>
          </GlassCard>
        </div>
      </div>

      {/* L1~L140 表格 */}
      <GlassCard className="relative p-4">
        <div className="flex flex-wrap items-center gap-2">
          <GlassActionButton size="md" pendingLabel="读取中" successLabel="已读取" errorLabel="失败，重试" resetAfter={1800} onAction={readPage}>
            读取本页
          </GlassActionButton>
          <GlassActionButton size="md" pendingLabel="读取中" successLabel="已读取" errorLabel="失败，重试" resetAfter={1800} onAction={batchRead}>
            批量读取
          </GlassActionButton>
          <GlassActionButton size="md" pendingLabel="写入中" successLabel="已写入" errorLabel="失败，重试" resetAfter={1800} onAction={writePage}>
            写入本页
          </GlassActionButton>
          <GlassActionButton size="md" pendingLabel="写入中" successLabel="已写入" errorLabel="失败，重试" resetAfter={1800} onAction={batchWrite}>
            批量写入
          </GlassActionButton>
          <ApplyButton />
          <span className="ml-auto text-xs text-[#6E6E73]">
            已选 {selected.size}/{MAX_BATCH_SELECT}
          </span>
        </div>

        <div className="mt-3 overflow-x-auto">
          <table className="w-full min-w-[860px] border-separate border-spacing-0 text-sm">
            <thead>
              <tr className="text-xs text-[#6E6E73]">
                <th className="border-b border-slate-200 px-2 py-2 text-left font-medium">序号</th>
                <th className="border-b border-slate-200 px-2 py-2 text-left font-medium">
                  长度 mm <span className="font-normal">({tagA}[45..144]/[150..189])</span>
                </th>
                <th className="border-b border-slate-200 px-2 py-2 text-left font-medium">
                  各段使用参数 <span className="font-normal">({tagA}[283..382]/[190..229])</span>
                </th>
                <th className="border-b border-slate-200 px-2 py-2 text-center font-medium">
                  段数 {tagA}[{SEGMENT_INDEX}]：{segment === null ? '—' : trimNum(segment)}
                </th>
                <th className="border-b border-slate-200 px-2 py-2 text-center font-medium">操作</th>
                <th className="border-b border-slate-200 px-2 py-2 text-center font-medium">勾选</th>
              </tr>
            </thead>
            <tbody>
              {currentRows.map((r) => {
                const d = dirtyRows.get(r)
                return (
                  <tr key={r} className={d ? 'bg-sky-50/50' : ''}>
                    <td className="border-b border-slate-100 px-2 py-1.5 font-medium text-[#1D1D1F]">L{r}</td>
                    <td className="border-b border-slate-100 px-2 py-1.5">
                      <input
                        type="text"
                        inputMode="decimal"
                        aria-label={`L${r} 长度`}
                        value={rowText(r, 'len')}
                        onChange={(e) => onCellChange(r, 'len', e.target.value)}
                        className={CELL_INPUT}
                      />
                    </td>
                    <td className="border-b border-slate-100 px-2 py-1.5">
                      <input
                        type="text"
                        inputMode="decimal"
                        aria-label={`L${r} 各段使用参数`}
                        value={rowText(r, 'param')}
                        onChange={(e) => onCellChange(r, 'param', e.target.value)}
                        className={CELL_INPUT}
                      />
                    </td>
                    <td className="border-b border-slate-100 px-2 py-1.5 text-center text-xs text-[#6E6E73]">—</td>
                    <td className="border-b border-slate-100 px-2 py-1.5 text-center">
                      <GlassButton size="sm" disabled={!d} onClick={() => void writeRow(r)}>
                        写
                      </GlassButton>
                    </td>
                    <td className="border-b border-slate-100 px-2 py-1.5 text-center">
                      <input
                        type="checkbox"
                        aria-label={`勾选 L${r}`}
                        checked={selected.has(r)}
                        onChange={() => toggleSelect(r)}
                        className="size-4 accent-[#0EA5E9]"
                      />
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>

        <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
          <span className="text-xs text-[#6E6E73]">
            共 {ROW_COUNT} 行（L1~L140）· 行尾「写」= 写该行改动地址（单地址逐个写）
          </span>
          <div className="flex items-center gap-2">
            <GlassButton size="sm" icon={<ChevronLeft />} iconPosition="start" disabled={page <= 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>
              上一页
            </GlassButton>
            <span className="text-xs font-medium text-[#1D1D1F]">
              第 {page + 1}/{TOTAL_PAGES} 页
            </span>
            <GlassButton size="sm" icon={<ChevronRight />} iconPosition="end" disabled={page >= TOTAL_PAGES - 1} onClick={() => setPage((p) => Math.min(TOTAL_PAGES - 1, p + 1))}>
              下一页
            </GlassButton>
          </div>
        </div>
      </GlassCard>
    </div>
  )
}
