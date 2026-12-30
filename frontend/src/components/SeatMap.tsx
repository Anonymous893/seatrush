import { Minus, Plus } from 'lucide-react'
import { memo, useLayoutEffect, useMemo, useRef, useState, type KeyboardEvent } from 'react'
import { money } from '../lib/format'
import { bounds, neighbour, seatLabel, type PlacedSeat } from '../lib/seating'
import type { Section } from '../lib/types'

const TIERS = ['var(--color-tier-1)', 'var(--color-tier-2)', 'var(--color-tier-3)', 'var(--color-tier-4)']
export const tierColor = (tier: number) => TIERS[tier - 1] ?? TIERS[3]!

interface SeatDotProps {
  seat: PlacedSeat
  color: string
  sectionName: string
  selected: boolean
  tabbable: boolean
}

/** Memoized because the map can hold hundreds of seats and a live update touches only a few. */
const SeatDot = memo(function SeatDot({ seat, color, sectionName, selected, tabbable }: SeatDotProps) {
  const free = seat.status === 'AVAILABLE'
  return (
    <circle
      data-seat={seat.id}
      className="seat"
      cx={seat.x}
      cy={seat.y}
      r={selected ? 9 : free ? 7 : 5}
      fill={selected ? 'var(--color-flare)' : free ? color : 'var(--color-taken)'}
      role="checkbox"
      aria-checked={selected}
      aria-disabled={!free && !selected}
      aria-label={`${sectionName}, ${seatLabel(seat)}, ${free || selected ? money(seat.priceCents) : 'taken'}`}
      tabIndex={tabbable ? 0 : -1}
    />
  )
})

export function SeatMap({
  seats,
  sections,
  selected,
  flashes,
  onToggle,
}: {
  seats: PlacedSeat[]
  sections: Section[]
  selected: ReadonlySet<number>
  flashes: { key: number; x: number; y: number }[]
  onToggle: (seat: PlacedSeat) => void
}) {
  const svg = useRef<SVGSVGElement>(null)
  const scroller = useRef<HTMLDivElement>(null)
  const [zoom, setZoom] = useState(() => (matchMedia('(max-width: 640px)').matches ? 1.8 : 1))
  const [active, setActive] = useState<number | null>(null)
  const [hovered, setHovered] = useState<number | null>(null)
  const byCode = useMemo(() => new Map(sections.map((s) => [s.code, s])), [sections])
  const byId = useMemo(() => new Map(seats.map((s) => [s.id, s])), [seats])
  const box = useMemo(() => bounds(seats), [seats])
  const tabStop = active ?? seats.find((s) => s.status === 'AVAILABLE')?.id

  // The stage is in the middle, so keep the middle in view when the map is wider than the screen.
  useLayoutEffect(() => {
    const view = scroller.current!
    view.scrollLeft = (view.scrollWidth - view.clientWidth) / 2
  }, [zoom])

  const seatOf = (target: EventTarget) => byId.get(Number((target as SVGElement).dataset?.seat))

  function onKeyDown(event: KeyboardEvent) {
    const seat = seatOf(event.target)
    if (!seat) return
    if (event.key === ' ' || event.key === 'Enter') {
      event.preventDefault()
      onToggle(seat)
      return
    }
    const next = neighbour(seats, seat, event.key)
    if (next) {
      event.preventDefault()
      setActive(next.id)
      svg.current?.querySelector<SVGCircleElement>(`[data-seat="${next.id}"]`)?.focus()
    }
  }

  const tip = hovered === null ? undefined : byId.get(hovered)
  const step = (by: number) => setZoom((z) => Math.min(3, Math.max(1, Math.round((z + by) * 10) / 10)))

  return (
    <div className="relative">
      <div ref={scroller} className="max-h-[70vh] overflow-auto overscroll-contain rounded-xl bg-paper ring-1 ring-line">
        <svg
          ref={svg}
          viewBox={`${box.x} ${box.y} ${box.width} ${box.height}`}
          style={{ width: `${zoom * 100}%`, maxWidth: 'none' }}
          className="block"
          role="group"
          aria-label="Seat map. Use the arrow keys to move between seats and space to select."
          onClick={(e) => {
            const seat = seatOf(e.target)
            if (seat) onToggle(seat)
          }}
          onKeyDown={onKeyDown}
          onFocus={(e) => setActive(seatOf(e.target)?.id ?? active)}
          onPointerOver={(e) => setHovered(e.pointerType === 'mouse' ? (seatOf(e.target)?.id ?? null) : null)}
          onPointerLeave={() => setHovered(null)}
        >
          <path d="M-130 10 H130 L108 88 Q0 122 -108 88Z" fill="var(--color-ink)" />
          <text y={62} textAnchor="middle" fill="white" fontSize={20} fontWeight={700} style={{ fontStretch: '125%' }}>
            Stage
          </text>
          {seats.map((seat) => {
            const section = byCode.get(seat.section)!
            return (
              <SeatDot
                key={seat.id}
                seat={seat}
                color={tierColor(section.tier)}
                sectionName={section.name}
                selected={selected.has(seat.id)}
                tabbable={seat.id === tabStop}
              />
            )
          })}
          {flashes.map((f) => (
            <circle key={f.key} className="seat-flash" cx={f.x} cy={f.y} r={7} />
          ))}
          {tip && <SeatTip seat={tip} name={byCode.get(tip.section)!.name} box={box} />}
        </svg>
      </div>
      <div className="absolute right-3 top-3 flex flex-col overflow-hidden rounded-lg bg-paper shadow-sm ring-1 ring-line">
        <button type="button" className="grid size-11 place-items-center hover:bg-wash disabled:opacity-40" aria-label="Zoom in" disabled={zoom >= 3} onClick={() => step(0.4)}>
          <Plus className="size-5" />
        </button>
        <button type="button" className="grid size-11 place-items-center border-t border-line hover:bg-wash disabled:opacity-40" aria-label="Zoom out" disabled={zoom <= 1} onClick={() => step(-0.4)}>
          <Minus className="size-5" />
        </button>
      </div>
    </div>
  )
}

function SeatTip({ seat, name, box }: { seat: PlacedSeat; name: string; box: ReturnType<typeof bounds> }) {
  const width = 190
  const x = Math.min(Math.max(seat.x - width / 2, box.x + 6), box.x + box.width - width - 6)
  const y = seat.y > 90 ? seat.y - 72 : seat.y + 16
  return (
    <g pointerEvents="none" transform={`translate(${x} ${y})`} aria-hidden>
      <rect width={width} height={56} rx={8} fill="var(--color-ink)" />
      <text x={12} y={23} fill="white" fontSize={15} fontWeight={700}>
        {name}
      </text>
      <text x={12} y={43} fill="white" fontSize={14}>
        {seatLabel(seat)} · {seat.status === 'AVAILABLE' ? money(seat.priceCents) : 'taken'}
      </text>
    </g>
  )
}
