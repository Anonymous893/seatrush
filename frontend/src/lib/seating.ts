import type { Seat, Section } from './types'

export interface PlacedSeat extends Seat {
  x: number
  y: number
}

const ROW_GAP = 20

/** Seats sit on arcs around the stage, which is at the origin. Angle 0 is house left and 90 is dead center. */
export function placeSeats(seats: Seat[], sections: Section[]): PlacedSeat[] {
  const byCode = new Map(sections.map((s) => [s.code, s]))
  return seats.flatMap((seat) => {
    const section = byCode.get(seat.section)
    if (!section) return []
    const radius = section.innerRadius + (seat.row.charCodeAt(0) - 65) * ROW_GAP
    const step = (section.endAngle - section.startAngle) / section.seatsPerRow
    const angle = ((section.startAngle + (seat.number - 0.5) * step) * Math.PI) / 180
    return [{ ...seat, x: -radius * Math.cos(angle), y: radius * Math.sin(angle) }]
  })
}

export function bounds(seats: PlacedSeat[]) {
  const xs = seats.map((s) => s.x)
  const maxY = Math.max(...seats.map((s) => s.y))
  const half = Math.max(...xs.map(Math.abs)) + 24
  return { x: -half, y: -10, width: half * 2, height: maxY + 40 }
}

/** The closest free seats in one unbroken run: front rows first, then the most central run in the row. */
export function bestTogether(seats: PlacedSeat[], size: number): PlacedSeat[] {
  let best: { seats: PlacedSeat[]; score: number } | undefined
  let run: PlacedSeat[] = []
  let previous: PlacedSeat | undefined
  for (const seat of seats) {
    const adjacent =
      previous?.section === seat.section && previous.row === seat.row && previous.number === seat.number - 1
    if (seat.status !== 'AVAILABLE') run = []
    else run = adjacent ? [...run, seat].slice(-size) : [seat]
    previous = seat
    if (run.length === size) {
      const center = run.reduce((sum, s) => sum + s.x, 0) / size
      const score = Math.hypot(seat.x, seat.y) + Math.abs(center) * 0.35
      if (!best || score < best.score) best = { seats: run, score }
    }
  }
  return best?.seats ?? []
}

/** Finds the neighbour an arrow key should move to. */
export function neighbour(seats: PlacedSeat[], from: PlacedSeat, key: string): PlacedSeat | undefined {
  const direction = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[key]
  if (!direction) return undefined
  const [dx, dy] = direction as [number, number]
  let best: PlacedSeat | undefined
  let bestScore = Infinity
  for (const seat of seats) {
    const x = seat.x - from.x
    const y = seat.y - from.y
    const along = x * dx + y * dy
    if (along < 4) continue
    const across = Math.abs(x * dy + y * dx)
    const score = along + across * 3
    if (score < bestScore) {
      best = seat
      bestScore = score
    }
  }
  return best
}

export const seatLabel = (seat: { row: string; number: number }) => `Row ${seat.row}, seat ${seat.number}`
