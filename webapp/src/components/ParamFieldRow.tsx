import { fmt4 } from '@/lib/format'

export interface ParamFieldRowProps {
  name: string
  address: string
  unit: string
  value: number | null
  /** 已修改未写入。 */
  dirty?: boolean
  onEdit: () => void
}

/** 参数页字段行：名称 + 地址（小字）+ 值（4 位小数，未读显示 —）+ 单位；点击弹出编辑框。 */
export function ParamFieldRow({ name, address, unit, value, dirty = false, onEdit }: ParamFieldRowProps) {
  return (
    <button
      type="button"
      onClick={onEdit}
      className="flex w-full items-center justify-between gap-2 rounded-2xl px-3 py-2 text-left transition-colors hover:bg-sky-50/80"
    >
      <span className="flex min-w-0 flex-col">
        <span className="truncate text-[13px] font-medium text-[#1D1D1F]">{name}</span>
        <span className="text-xs text-[#6E6E73]">{address}</span>
      </span>
      <span className="flex shrink-0 items-baseline gap-1.5">
        {dirty && <span className="size-1.5 self-center rounded-full bg-[#0EA5E9]" title="已修改未写入" />}
        <span className={`font-semibold tabular-nums ${value === null ? 'font-normal text-[#6E6E73]' : dirty ? 'text-[#0284C7]' : 'text-[#1D1D1F]'}`}>
          {value === null ? '—' : fmt4(value)}
        </span>
        {unit && <span className="text-xs text-[#6E6E73]">{unit}</span>}
      </span>
    </button>
  )
}
