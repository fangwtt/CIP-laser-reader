// 激光参数页：两列玻璃分组卡片 + 单列「激光参数」。点字段弹玻璃输入框改值；
// 操作条：读取本页 / 写入本页（只写已修改字段）/ 套用（写 A[7]=1）。写入成功后不自动套用。

import { useMemo, useState } from 'react'

import { ApplyButton } from '@/components/ApplyButton'
import { EditValueDialog } from '@/components/EditValueDialog'
import { ParamFieldRow } from '@/components/ParamFieldRow'
import { GlassActionButton } from '@/components/liquid-glass/glass-action-button'
import { GlassCard } from '@/components/liquid-glass/glass-card'
import { toast } from '@/components/liquid-glass/glass-toast'
import { LASER_GROUPS, type FieldDef, type ParamGroupDef } from '@/lib/constants'
import { useSession } from '@/state/session'

interface GroupCardProps {
  def: ParamGroupDef
  tagA: string
  dirty: ReadonlyMap<string, number>
  getValue: (tag: string, index: number) => number | null
  onEdit: (field: FieldDef) => void
}

function GroupCard({ def, tagA, dirty, getValue, onEdit }: GroupCardProps) {
  return (
    <GlassCard className="relative p-4">
      <h3 className="text-sm font-semibold text-[#1D1D1F]">{def.title}</h3>
      <div className={`mt-2 flex flex-col gap-0.5 ${def.wide ? 'md:grid md:grid-cols-2' : ''}`}>
        {def.fields.map((f) => {
          const key = `${tagA}|${f.index}`
          return (
            <ParamFieldRow
              key={key}
              name={f.name}
              address={`${tagA}[${f.index}]`}
              unit={f.unit}
              value={getValue(tagA, f.index)}
              dirty={dirty.has(key)}
              onEdit={() => onEdit(f)}
            />
          )
        })}
      </div>
    </GlassCard>
  )
}

export function LaserParamsPage() {
  const { laserTag, getValue, readValue, write } = useSession()
  const tagA = laserTag('A')
  const [dirty, setDirty] = useState<ReadonlyMap<string, number>>(new Map())
  const [editing, setEditing] = useState<FieldDef | null>(null)

  const allFields = useMemo(() => LASER_GROUPS.flatMap((g) => g.fields), [])

  const readPage = async () => {
    let okCount = 0
    for (const f of allFields) {
      const v = await readValue(tagA, f.index)
      if (v !== null) okCount++
    }
    toast.success('读取本页完成', { description: `成功 ${okCount}/${allFields.length} 项` })
  }

  const writePage = async () => {
    const entries = [...dirty.entries()]
    if (entries.length === 0) {
      toast('没有需要写入的修改')
      return
    }
    let okCount = 0
    for (const [key, value] of entries) {
      const index = Number(key.split('|')[1])
      const ok = await write(tagA, index, value)
      if (ok) {
        okCount++
        setDirty((prev) => {
          const next = new Map(prev)
          next.delete(key)
          return next
        })
      }
    }
    toast.success('写入本页完成', { description: `成功 ${okCount}/${entries.length} 项（未自动套用）` })
  }

  const confirmEdit = async (value: number): Promise<boolean> => {
    if (!editing) return false
    const ok = await write(tagA, editing.index, value)
    if (ok) {
      setDirty((prev) => {
        const next = new Map(prev)
        next.delete(`${tagA}|${editing.index}`)
        return next
      })
      toast.success('已写入', { description: `${editing.name} = ${value}${editing.unit ? ` ${editing.unit}` : ''}` })
    }
    return ok
  }

  return (
    <div className="flex flex-col gap-4">
      {/* 操作条 */}
      <GlassCard className="relative flex flex-wrap items-center gap-2 p-4">
        <GlassActionButton size="md" pendingLabel="读取中" successLabel="已读取" errorLabel="失败，重试" resetAfter={1800} onAction={readPage}>
          读取本页
        </GlassActionButton>
        <GlassActionButton size="md" pendingLabel="写入中" successLabel="已写入" errorLabel="失败，重试" resetAfter={1800} onAction={writePage}>
          写入本页
        </GlassActionButton>
        <ApplyButton />
        <p className="w-full text-xs text-[#6E6E73] md:ml-2 md:w-auto">
          共 {allFields.length} 项 · 写入本页仅写修改过的字段，写入成功后不自动套用
        </p>
      </GlassCard>

      {/* 两列分组卡片 */}
      <div className="grid gap-4 md:grid-cols-2">
        {LASER_GROUPS.filter((g) => !g.wide).map((g) => (
          <GroupCard key={g.title} def={g} tagA={tagA} dirty={dirty} getValue={getValue} onEdit={setEditing} />
        ))}
      </div>

      {/* 单列激光参数 */}
      {LASER_GROUPS.filter((g) => g.wide).map((g) => (
        <GroupCard key={g.title} def={g} tagA={tagA} dirty={dirty} getValue={getValue} onEdit={setEditing} />
      ))}

      <EditValueDialog
        open={editing !== null}
        onClose={() => setEditing(null)}
        title={editing?.name ?? ''}
        address={editing ? `${tagA}[${editing.index}]` : ''}
        unit={editing?.unit ?? ''}
        current={editing ? getValue(tagA, editing.index) : null}
        onConfirm={confirmEdit}
      />
    </div>
  )
}
