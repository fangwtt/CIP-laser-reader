import { GlassButtonGroup, GlassButtonGroupItem, GlassButtonGroupText } from '@/components/liquid-glass/glass-button-group'
import { useSession } from '@/state/session'

/** 顶部常驻当前激光选择：L1~Ln（n = laserCount）。 */
export function LaserChips() {
  const { settings, setLaser } = useSession()
  const n = Math.min(8, Math.max(1, Math.round(settings.laserCount)))

  return (
    <div className="overflow-x-auto">
      <GlassButtonGroup size="sm" aria-label="当前激光" className="min-w-max">
        <GlassButtonGroupText>激光</GlassButtonGroupText>
        {Array.from({ length: n }, (_, i) => {
          const laser = i + 1
          const selected = settings.laser === laser
          return (
            <GlassButtonGroupItem
              key={laser}
              aria-pressed={selected}
              className={selected ? 'bg-sky-100 text-[#0284C7]' : ''}
              onClick={() => setLaser(laser)}
            >
              L{laser}
            </GlassButtonGroupItem>
          )
        })}
      </GlassButtonGroup>
    </div>
  )
}
