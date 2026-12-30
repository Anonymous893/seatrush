import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { QRCodeSVG } from 'qrcode.react'
import { useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router'
import { Button, FormError, LinkButton, LoadFailed, Loading, Notice, Panel } from '../components/ui'
import { api } from '../lib/api'
import { countdown, fullDate, money } from '../lib/format'
import { seatLabel } from '../lib/seating'
import type { Booking, EventDetail } from '../lib/types'

export function BookingPage() {
  const id = useParams().id!
  const booking = useQuery({
    queryKey: ['booking', id],
    queryFn: () => api.booking(id),
    // The confirmation arrives over Kafka, so keep asking until the booking settles.
    refetchInterval: (query) => (query.state.data?.status === 'PENDING' ? 1500 : false),
  })
  const eventId = booking.data?.eventId
  const event = useQuery({ queryKey: ['event', eventId], queryFn: () => api.event(eventId!), enabled: !!eventId })

  if (booking.isPending) return <Loading label="Loading your booking" />
  if (booking.isError) return <LoadFailed error={booking.error} retry={() => void booking.refetch()} />
  const again = { to: `/events/${booking.data.eventId}`, label: 'Back to the seat map' }
  switch (booking.data.status) {
    case 'PENDING':
      return <Checkout booking={booking.data} event={event.data} />
    case 'CONFIRMED':
      return <Tickets booking={booking.data} event={event.data} />
    case 'EXPIRED':
      return (
        <Notice title="Your hold ran out" action={again}>
          The seats went back on sale. If a payment went through after that, it is refunded automatically.
        </Notice>
      )
    case 'CANCELLED':
      return (
        <Notice title="This booking was cancelled" action={again}>
          The seats are back on sale, and any payment is being refunded.
        </Notice>
      )
  }
}

const sectionName = (event: EventDetail | undefined, code: string) =>
  event?.venue.sections.find((s) => s.code === code)?.name ?? code

function useNow() {
  const [now, setNow] = useState(Date.now)
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 500)
    return () => clearInterval(timer)
  }, [])
  return now
}

const CARDS = [
  { id: 'pm_card_visa', label: 'Visa ending 4242', result: 'Payment succeeds' },
  { id: 'pm_card_chargeDeclined', label: 'Visa ending 0002', result: 'Card is declined' },
  { id: 'pm_card_chargeDeclinedInsufficientFunds', label: 'Visa ending 9995', result: 'Not enough funds' },
]

function useCancel(booking: Booking) {
  const queries = useQueryClient()
  return useMutation({
    mutationFn: () => api.cancelBooking(booking.id),
    onSuccess: (updated) => {
      queries.setQueryData(['booking', booking.id], updated)
      void queries.invalidateQueries({ queryKey: ['bookings'] })
    },
  })
}

function Checkout({ booking, event }: { booking: Booking; event?: EventDetail }) {
  const queries = useQueryClient()
  const now = useNow()
  const [card, setCard] = useState(CARDS[0]!.id)
  const key = useRef(crypto.randomUUID())
  const config = useQuery({ queryKey: ['payment-config'], queryFn: api.paymentConfig, staleTime: Infinity })
  const cancel = useCancel(booking)
  const pay = useMutation({
    mutationFn: () => api.pay(booking.id, card, key.current),
    onSuccess: (payment) => {
      if (payment.redirectUrl) location.assign(payment.redirectUrl)
      // A decline settles this attempt, so the next one needs its own key.
      if (payment.status === 'FAILED') key.current = crypto.randomUUID()
      else void queries.invalidateQueries({ queryKey: ['bookings'] })
    },
  })
  const left = new Date(booking.expiresAt).getTime() - now
  const failed = pay.error?.message ?? pay.data?.failureReason
  const paid = pay.data?.status === 'SUCCEEDED'
  const stripe = config.data?.provider === 'stripe'

  return (
    <div className="mx-auto grid max-w-4xl gap-6 md:grid-cols-[minmax(0,1fr)_20rem]">
      <div>
        <h1 className="wide text-3xl">Check out</h1>
        <p className="mt-2 flex items-baseline gap-3" role="timer">
          <span className="wide text-4xl tabular-nums text-flare-ink">{countdown(left)}</span>
          <span className="text-ink-2">left to pay before your seats go back on sale</span>
        </p>
        <Panel className="mt-6">
          {stripe ? (
            <p className="text-ink-2">You will finish the payment on Stripe and then come straight back here.</p>
          ) : (
            <fieldset>
              <legend className="font-semibold">Choose a test card</legend>
              <p className="text-sm text-ink-2">No real money moves. Each card shows a different outcome.</p>
              <div className="mt-3 space-y-2">
                {CARDS.map((c) => (
                  <label key={c.id} className="flex min-h-14 cursor-pointer items-center gap-3 rounded-lg px-4 ring-1 ring-inset ring-line has-checked:ring-2 has-checked:ring-ink">
                    <input type="radio" name="card" value={c.id} checked={card === c.id} onChange={() => setCard(c.id)} className="size-4 accent-ink" />
                    <span className="flex-1 font-semibold">{c.label}</span>
                    <span className="text-sm text-ink-2">{c.result}</span>
                  </label>
                ))}
              </div>
            </fieldset>
          )}
          {(failed || cancel.error) && (
            <div className="mt-4">
              <FormError>{failed ?? cancel.error?.message}</FormError>
            </div>
          )}
          <div className="mt-5 flex flex-wrap gap-3">
            <Button className="flex-1" busy={pay.isPending || paid} disabled={left <= 0} onClick={() => pay.mutate()}>
              {paid ? 'Issuing your tickets' : `Pay ${money(booking.totalCents)}`}
            </Button>
            <Button look="secondary" busy={cancel.isPending} disabled={pay.isPending || paid} onClick={() => cancel.mutate()}>
              Release seats
            </Button>
          </div>
        </Panel>
      </div>
      <Panel className="self-start">
        <h2 className="wide text-lg leading-tight">{booking.eventTitle}</h2>
        <p className="mt-1 text-sm text-ink-2">
          {fullDate(booking.startsAt)}
          <br />
          {booking.venueName}
        </p>
        <ul className="mt-4 divide-y divide-line border-y border-line">
          {booking.seats.map((s) => (
            <li key={s.seatId} className="flex justify-between gap-3 py-2">
              <span>
                <span className="block text-sm text-ink-2">{sectionName(event, s.section)}</span>
                {seatLabel(s)}
              </span>
              <span className="tabular-nums">{money(s.priceCents)}</span>
            </li>
          ))}
        </ul>
        <p className="mt-4 flex items-baseline justify-between">
          Total <span className="wide text-2xl tabular-nums">{money(booking.totalCents)}</span>
        </p>
      </Panel>
    </div>
  )
}

function Tickets({ booking, event }: { booking: Booking; event?: EventDetail }) {
  const cancel = useCancel(booking)
  const [confirming, setConfirming] = useState(false)
  const upcoming = new Date(booking.startsAt) > new Date()
  return (
    <div className="mx-auto max-w-3xl">
      <h1 className="wide text-3xl sm:text-4xl">You're going</h1>
      <p className="mt-2 text-ink-2">
        Booking <span className="font-semibold text-ink">{booking.reference}</span>. Show each code at the door, on your phone or on paper.
      </p>
      <ul className="mt-6 space-y-4">
        {booking.seats.map((s) => (
          <li key={s.seatId} className="flex overflow-hidden rounded-xl bg-paper ring-1 ring-line max-sm:flex-col">
            <div className="flex-1 p-5">
              <p className="wide text-xl leading-tight">{booking.eventTitle}</p>
              <p className="mt-1 text-sm text-ink-2">
                {fullDate(booking.startsAt)}
                <br />
                {booking.venueName}
              </p>
              <dl className="mt-4 flex flex-wrap gap-x-8 gap-y-2">
                {[
                  ['Section', sectionName(event, s.section)],
                  ['Row', s.row],
                  ['Seat', s.number],
                ].map(([label, value]) => (
                  <div key={label}>
                    <dt className="text-sm text-ink-2">{label}</dt>
                    <dd className="wide text-xl">{value}</dd>
                  </div>
                ))}
              </dl>
            </div>
            <div className="grid place-items-center gap-2 border-dashed border-line p-5 max-sm:border-t-2 sm:border-l-2">
              <QRCodeSVG value={s.ticketCode ?? ''} size={136} title={`Ticket code for ${seatLabel(s)}`} />
              <span className="text-sm text-ink-2">{s.checkedInAt ? 'Used' : 'Admit one'}</span>
            </div>
          </li>
        ))}
      </ul>
      {cancel.error && (
        <div className="mt-4">
          <FormError>{cancel.error.message}</FormError>
        </div>
      )}
      <div className="mt-6 flex flex-wrap items-center gap-3">
        <LinkButton to="/">Browse more events</LinkButton>
        {upcoming &&
          (confirming ? (
            <>
              <Button look="danger" busy={cancel.isPending} onClick={() => cancel.mutate()}>
                Cancel and refund {money(booking.totalCents)}
              </Button>
              <Button look="secondary" onClick={() => setConfirming(false)}>
                Keep tickets
              </Button>
            </>
          ) : (
            <Button look="secondary" onClick={() => setConfirming(true)}>
              Cancel booking
            </Button>
          ))}
      </div>
    </div>
  )
}
