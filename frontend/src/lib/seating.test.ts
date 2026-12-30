import { describe, expect, it } from 'vitest'
import { bestTogether, neighbour, placeSeats } from './seating'
import type { Seat, Section } from './types'

const section: Section = {
  code: 'A', name: 'Floor', tier: 1, rows: 2, seatsPerRow: 10, innerRadius: 100, startAngle: 30, endAngle: 150,
}

function house(taken: number[] = []): Seat[] {
  return ['A', 'B'].flatMap((row, r) =>
    Array.from({ length: 10 }, (_, i) => ({
      id: r * 10 + i + 1, section: 'A', row, number: i + 1, priceCents: 100,
      status: taken.includes(r * 10 + i + 1) ? ('SOLD' as const) : ('AVAILABLE' as const),
    })),
  )
}

const ids = (seats: { id: number }[]) => seats.map((s) => s.id)

describe('placeSeats', () => {
  it('mirrors a section around the center aisle and pushes later rows back', () => {
    const seats = placeSeats(house(), [section])
    expect(seats[0]!.x).toBeCloseTo(-seats[9]!.x)
    expect(seats[0]!.x).toBeLessThan(0)
    expect(seats[14]!.y).toBeGreaterThan(seats[4]!.y)
  })
})

describe('bestTogether', () => {
  it('picks the middle of the front row', () => {
    expect(ids(bestTogether(placeSeats(house(), [section]), 2))).toEqual([5, 6])
  })
  it('never spans a taken seat', () => {
    expect(ids(bestTogether(placeSeats(house([5]), [section]), 4))).toEqual([6, 7, 8, 9])
  })
  it('moves back a row when the front cannot seat the group', () => {
    const picked = ids(bestTogether(placeSeats(house([3, 6, 9]), [section]), 4))
    expect(picked).toEqual([14, 15, 16, 17])
  })
  it('returns nothing when no run is long enough', () => {
    const everyOther = Array.from({ length: 10 }, (_, i) => i * 2 + 1)
    expect(bestTogether(placeSeats(house(everyOther), [section]), 2)).toEqual([])
  })
})

describe('neighbour', () => {
  it('moves along the row and between rows', () => {
    const seats = placeSeats(house(), [section])
    const from = seats[4]!
    expect(neighbour(seats, from, 'ArrowRight')?.id).toBe(6)
    expect(neighbour(seats, from, 'ArrowLeft')?.id).toBe(4)
    expect(neighbour(seats, from, 'ArrowDown')?.id).toBe(15)
    expect(neighbour(seats, from, 'Enter')).toBeUndefined()
  })
})
