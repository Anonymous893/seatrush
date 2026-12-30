import type { Booking, EventDetail, Seat, SeatsChanged, SeatStatus } from '../lib/types'
import { demoEvents } from './catalog'
import { hash, seeded } from './random'

const STORAGE_KEY = 'seatrush-demo'
export const HOLD_MS = 8 * 60_000

interface Saved {
  events: EventDetail[]
  bookings: Booking[]
}

function load(): Saved {
  try {
    const saved = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null') as Saved | null
    if (saved) return saved
  } catch {
    // Unreadable state is not worth keeping. Start again.
  }
  return { events: [], bookings: [] }
}

const saved = load()
const catalog = demoEvents()
const houses = new Map<string, Seat[]>()
const listeners = new Set<(change: SeatsChanged) => void>()

export const events = () => [...catalog, ...saved.events]
export const findEvent = (id: string) => events().find((e) => e.id === id)
export const bookings = () => saved.bookings
export const findBooking = (id: string) => saved.bookings.find((b) => b.id === id)

export function save() {
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(saved))
}

export function addEvent(event: EventDetail) {
  saved.events.push(event)
  save()
}

export function addBooking(booking: Booking) {
  saved.bookings.unshift(booking)
  save()
}

/** Seats of an event: a fixed crowd of past buyers, with this visitor's own bookings on top. */
export function seatsOf(event: EventDetail): Seat[] {
  const known = houses.get(event.id)
  if (known) return known
  const random = seeded(hash(event.id))
  const isDemoEvent = event.id.startsWith('de300000')
  const fill = isDemoEvent ? 0.2 + random() * 0.5 : 0
  let id = hash(event.id) % 100_000 * 1000
  const seats: Seat[] = event.venue.sections.flatMap((s) =>
    Array.from({ length: s.rows * s.seatsPerRow }, (_, i) => ({
      id: ++id,
      section: s.code,
      row: String.fromCharCode(65 + Math.floor(i / s.seatsPerRow)),
      number: (i % s.seatsPerRow) + 1,
      priceCents: event.prices[s.code]!,
      status: 'AVAILABLE' as SeatStatus,
    })),
  )
  // People buy in groups, so sell in runs and not seat by seat.
  for (let i = 0; i < seats.length; ) {
    const party = 1 + Math.floor(random() * 4)
    if (random() < fill) for (const seat of seats.slice(i, i + party)) seat.status = 'SOLD'
    i += party
  }
  for (const booking of saved.bookings) {
    if (booking.eventId !== event.id) continue
    const status = booking.status === 'CONFIRMED' ? 'SOLD' : booking.status === 'PENDING' ? 'HELD' : 'AVAILABLE'
    for (const line of booking.seats) {
      const seat = seats.find((s) => s.id === line.seatId)
      if (seat) seat.status = status
    }
  }
  houses.set(event.id, seats)
  return seats
}

export function setStatus(eventId: string, seatIds: number[], status: SeatStatus) {
  for (const seat of seatsOf(findEvent(eventId)!)) if (seatIds.includes(seat.id)) seat.status = status
  for (const listener of listeners) listener({ eventId, seatIds, status })
}

export function onSeatChange(listener: (change: SeatsChanged) => void) {
  listeners.add(listener)
  return () => void listeners.delete(listener)
}

/** Plays the part of the server's expiry job. */
export function expireOverdue() {
  for (const booking of saved.bookings) {
    if (booking.status === 'PENDING' && Date.parse(booking.expiresAt) < Date.now()) {
      booking.status = 'EXPIRED'
      setStatus(booking.eventId, booking.seats.map((s) => s.seatId), 'AVAILABLE')
      save()
    }
  }
}
