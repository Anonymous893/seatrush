import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { X } from 'lucide-react'
import { useMemo, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { Poster } from '../components/Poster'
import { SeatMap, tierColor } from '../components/SeatMap'
import { Button, FormError, LoadFailed, Loading, Notice, Panel } from '../components/ui'
import { api, ApiError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { count, fullDate, money } from '../lib/format'
import { useLiveSeats } from '../lib/live'
import { bestTogether, placeSeats, seatLabel, type PlacedSeat } from '../lib/seating'
import type { EventDetail, Seat, SeatsChanged } from '../lib/types'

const MAX_SEATS = 8

export function EventPage() {
  const id = useParams().id!
  const event = useQuery({ queryKey: ['event', id], queryFn: () => api.event(id) })
  const seats = useQuery({
    queryKey: ['seats', id],
    queryFn: () => api.seatMap(id),
    // Seats are created moments after an event is published, so an empty map is worth asking for again.
    refetchInterval: (query) => (query.state.data?.length === 0 ? 1500 : false),
  })

  if (event.isError) {
    return event.error instanceof ApiError && event.error.status === 404 ? (
      <Notice title="This event is not on sale" action={{ to: '/', label: 'Browse events' }} />
    ) : (
      <LoadFailed error={event.error} retry={() => void event.refetch()} />
    )
  }
  if (seats.isError) return <LoadFailed error={seats.error} retry={() => void seats.refetch()} />
  if (event.isPending || seats.isPending || seats.data.length === 0) return <Loading label="Loading the seat map" />
  return <SeatPicker key={id} event={event.data} seats={seats.data} />
}

function SeatPicker({ event, seats }: { event: EventDetail; seats: Seat[] }) {
  const { name, signIn } = useAuth()
  const navigate = useNavigate()
  const queries = useQueryClient()
  const [picked, setPicked] = useState<ReadonlySet<number>>(new Set())
  const [party, setParty] = useState(2)
  const [message, setMessage] = useState<string | null>(null)
  const [flashes, setFlashes] = useState<{ key: number; x: number; y: number }[]>([])
  const flashKey = useRef(0)
  /** One key per selection: retrying the same request can never create a second booking. */
  const attempt = useRef({ seats: '', key: '' })

  const placed = useMemo(() => placeSeats(seats, event.venue.sections), [seats, event.venue.sections])
  const sectionNames = useMemo(() => new Map(event.venue.sections.map((s) => [s.code, s.name])), [event.venue.sections])
  const selection = placed.filter((s) => picked.has(s.id))
  const available = placed.reduce((n, s) => n + (s.status === 'AVAILABLE' ? 1 : 0), 0)

  function drop(seatIds: number[]) {
    const lost = placed.filter((s) => seatIds.includes(s.id) && picked.has(s.id))
    if (lost.length === 0) return
    setPicked((current) => new Set([...current].filter((id) => !seatIds.includes(id))))
    setMessage(`${lost.map(seatLabel).join(' and ')} ${lost.length > 1 ? 'were' : 'was'} just taken by someone else.`)
  }

  const hold = useMutation({
    mutationFn: () => {
      const ids = [...picked].sort((a, b) => a - b)
      const fingerprint = ids.join()
      if (attempt.current.seats !== fingerprint) attempt.current = { seats: fingerprint, key: crypto.randomUUID() }
      return api.hold(event.id, ids, attempt.current.key)
    },
    onSuccess: (booking) => {
      queries.setQueryData(['booking', booking.id], booking)
      void queries.invalidateQueries({ queryKey: ['bookings'] })
      void navigate(`/bookings/${booking.id}`)
    },
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'SEATS_TAKEN') {
        drop(error.details.seatIds as number[])
        void queries.invalidateQueries({ queryKey: ['seats', event.id] })
      } else {
        setMessage(error.message)
      }
    },
  })

  const live = useLiveSeats(event.id, (change: SeatsChanged) => {
    if (change.status !== 'HELD') return
    // While our own request is in flight the first HELD message is ours.
    if (!hold.isPending && !hold.isSuccess) drop(change.seatIds)
    const rings = placed
      .filter((s) => change.seatIds.includes(s.id))
      .map(({ x, y }) => ({ key: ++flashKey.current, x, y }))
    setFlashes((current) => [...current.slice(-20), ...rings])
  })

  function toggle(seat: PlacedSeat) {
    if (picked.has(seat.id)) {
      setPicked(new Set([...picked].filter((id) => id !== seat.id)))
      setMessage(null)
    } else if (seat.status !== 'AVAILABLE') {
      setMessage(`${seatLabel(seat)} is taken.`)
    } else if (picked.size >= MAX_SEATS) {
      setMessage(`You can book up to ${MAX_SEATS} seats at a time.`)
    } else {
      setPicked(new Set([...picked, seat.id]))
      setMessage(null)
    }
  }

  function pickBest() {
    const best = bestTogether(placed, party)
    setPicked(new Set(best.map((s) => s.id)))
    setMessage(best.length ? null : `There are no ${party} seats together. Try a smaller group or pick on the map.`)
  }

  const total = selection.reduce((sum, s) => sum + s.priceCents, 0)

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
      <div className="min-w-0">
        <div className="flex items-start gap-4 sm:gap-6">
          <Poster id={event.id} category={event.category} imageUrl={event.imageUrl} className="hidden aspect-square w-36 shrink-0 rounded-xl sm:block" />
          <div>
            <h1 className="wide text-2xl leading-tight sm:text-4xl">{event.title}</h1>
            <p className="mt-2 font-semibold">{fullDate(event.startsAt)}</p>
            <p className="text-ink-2">
              {event.venue.name}, {event.venue.city}
            </p>
            <p className="mt-2 max-w-prose text-ink-2">{event.description}</p>
          </div>
        </div>

        <div className="mb-3 mt-6 flex flex-wrap items-center gap-x-5 gap-y-2 text-sm">
          <ul className="flex flex-wrap gap-x-4 gap-y-1">
            {[...new Map(event.venue.sections.map((s) => [s.tier, s])).values()].map((s) => (
              <li key={s.tier} className="flex items-center gap-1.5">
                <span className="size-3 rounded-full" style={{ background: tierColor(s.tier) }} />
                {money(event.prices[s.code]!)}
              </li>
            ))}
            <li className="flex items-center gap-1.5">
              <span className="size-3 rounded-full bg-flare" /> Yours
            </li>
            <li className="flex items-center gap-1.5">
              <span className="size-2.5 rounded-full bg-taken" /> Taken
            </li>
          </ul>
          <p className="ml-auto flex items-center gap-1.5 font-semibold" data-testid="live">
            <span className={`size-2 rounded-full ${live ? 'bg-good' : 'bg-ink-3'}`} aria-hidden />
            {live ? 'Live' : 'Reconnecting'} · {count(available)} of {count(placed.length)} seats left
          </p>
        </div>
        <SeatMap seats={placed} sections={event.venue.sections} selected={picked} flashes={flashes} onToggle={toggle} />
      </div>

      <aside className="lg:sticky lg:top-6 lg:self-start">
        <Panel>
          <h2 className="wide text-xl">Your seats</h2>
          <div className="mt-4 flex items-end gap-2">
            <label className="text-sm font-semibold">
              Group size
              <select
                value={party}
                onChange={(e) => setParty(Number(e.target.value))}
                className="mt-1 block min-h-11 w-24 rounded-lg bg-paper px-3 font-normal ring-1 ring-inset ring-line"
              >
                {Array.from({ length: MAX_SEATS }, (_, i) => (
                  <option key={i}>{i + 1}</option>
                ))}
              </select>
            </label>
            <Button look="secondary" className="flex-1" onClick={pickBest}>
              Find best seats
            </Button>
          </div>

          <div aria-live="polite" className="mt-4 empty:hidden">
            {message && <FormError>{message}</FormError>}
          </div>

          {selection.length === 0 ? (
            <p className="mt-4 text-ink-2">Tap seats on the map, or let us find the best ones together.</p>
          ) : (
            <ul className="mt-4 divide-y divide-line border-y border-line">
              {selection.map((seat) => (
                <li key={seat.id} className="flex items-center gap-2 py-1.5">
                  <span className="flex-1 leading-tight">
                    <span className="block text-sm text-ink-2">{sectionNames.get(seat.section)}</span>
                    {seatLabel(seat)}
                  </span>
                  <span className="tabular-nums">{money(seat.priceCents)}</span>
                  <button type="button" onClick={() => toggle(seat)} aria-label={`Remove ${seatLabel(seat)}`} className="grid size-11 place-items-center text-ink-3 hover:text-ink">
                    <X className="size-4" />
                  </button>
                </li>
              ))}
            </ul>
          )}
          {selection.length > 0 && (
            <p className="mt-4 flex items-baseline justify-between">
              <span>Total</span>
              <span className="wide text-2xl tabular-nums">{money(total)}</span>
            </p>
          )}
          <Button
            className="mt-4 w-full"
            disabled={selection.length === 0}
            busy={hold.isPending}
            onClick={() => (name ? hold.mutate() : signIn())}
          >
            {name ? 'Hold seats and check out' : 'Sign in to book'}
          </Button>
          <p className="mt-2 text-center text-sm text-ink-2">We hold your seats for 8 minutes while you pay.</p>
        </Panel>
      </aside>
    </div>
  )
}
