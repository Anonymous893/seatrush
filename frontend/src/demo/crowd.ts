import type { SeatsChanged } from '../lib/types'
import { findEvent, onSeatChange, seatsOf, setStatus } from './store'

/** Pretends to be other buyers while a seat map is open: they hold seats, then pay or change their minds. */
export function watchCrowd(eventId: string, onChange: (change: SeatsChanged) => void) {
  const stopListening = onSeatChange((change) => {
    if (change.eventId === eventId) onChange(change)
  })
  const event = findEvent(eventId)
  if (!event) return stopListening

  let timer: ReturnType<typeof setTimeout>
  const arrive = () => {
    const seats = seatsOf(event)
    const free = seats.filter((s) => s.status === 'AVAILABLE').length
    // Always leave enough open seats for the visitor to try the booking flow.
    if (free > seats.length * 0.12) {
      const start = Math.floor(Math.random() * seats.length)
      const party = 1 + Math.floor(Math.random() * 4)
      const group = seats.slice(start, start + party)
      const first = group[0]!
      if (group.every((s) => s.status === 'AVAILABLE' && s.section === first.section && s.row === first.row)) {
        const ids = group.map((s) => s.id)
        setStatus(eventId, ids, 'HELD')
        // Deliberately not cancelled on unmount: these buyers finish even if the visitor leaves the page.
        setTimeout(() => setStatus(eventId, ids, Math.random() < 0.7 ? 'SOLD' : 'AVAILABLE'), 4000 + Math.random() * 8000)
      }
    }
    timer = setTimeout(arrive, 500 + Math.random() * 1600)
  }
  timer = setTimeout(arrive, 1200)

  return () => {
    clearTimeout(timer)
    stopListening()
  }
}
