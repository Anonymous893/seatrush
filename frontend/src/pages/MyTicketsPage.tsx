import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { LoadFailed, Loading, Notice } from '../components/ui'
import { api } from '../lib/api'
import { dayAndTime, money } from '../lib/format'
import type { BookingStatus } from '../lib/types'

const STATUS: Record<BookingStatus, { label: string; className: string }> = {
  PENDING: { label: 'Waiting for payment', className: 'text-flare-ink' },
  CONFIRMED: { label: 'Confirmed', className: 'text-good' },
  EXPIRED: { label: 'Hold ran out', className: 'text-ink-2' },
  CANCELLED: { label: 'Cancelled', className: 'text-ink-2' },
}

export function MyTicketsPage() {
  const bookings = useQuery({ queryKey: ['bookings'], queryFn: api.bookings })
  if (bookings.isPending) return <Loading label="Loading your tickets" />
  if (bookings.isError) return <LoadFailed error={bookings.error} retry={() => void bookings.refetch()} />
  if (bookings.data.length === 0) {
    return (
      <Notice title="No tickets yet" action={{ to: '/', label: 'Browse events' }}>
        Tickets you buy will be waiting for you here.
      </Notice>
    )
  }
  return (
    <div className="mx-auto max-w-3xl">
      <h1 className="wide text-3xl">My tickets</h1>
      <ul className="mt-6 divide-y divide-line rounded-xl bg-paper ring-1 ring-line">
        {bookings.data.map((b) => (
          <li key={b.id} className="relative flex flex-wrap items-center gap-x-6 gap-y-1 p-5 hover:bg-wash">
            <div className="min-w-0 flex-1 basis-60">
              <Link to={`/bookings/${b.id}`} className="wide text-lg after:absolute after:inset-0">
                {b.eventTitle}
              </Link>
              <p className="text-sm text-ink-2">
                {dayAndTime(b.startsAt)} · {b.venueName}
              </p>
            </div>
            <div className="text-sm sm:text-right">
              <p className={`font-semibold ${STATUS[b.status].className}`}>{STATUS[b.status].label}</p>
              <p className="text-ink-2">
                {b.seats.length} {b.seats.length === 1 ? 'seat' : 'seats'}, {money(b.totalCents)}
              </p>
            </div>
          </li>
        ))}
      </ul>
    </div>
  )
}
