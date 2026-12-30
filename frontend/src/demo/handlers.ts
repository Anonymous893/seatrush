import { delay, http, HttpResponse } from 'msw'
import type {
  Admission, Booking, DailySales, EventDetail, EventReport, EventSales, EventSummary, NewEvent, Overview, Payment, Seat,
} from '../lib/types'
import { VENUES } from './catalog'
import { hash, seeded } from './random'
import { addBooking, addEvent, bookings, events, expireOverdue, findBooking, findEvent, HOLD_MS, save, seatsOf, setStatus } from './store'

const problem = (status: number, code: string, detail: string, extra: object = {}) =>
  HttpResponse.json({ status, code, detail, ...extra }, { status })
const notFound = (what: string) => problem(404, 'NOT_FOUND', `${what} was not found`)

function summary(e: EventDetail): EventSummary {
  const prices = Object.values(e.prices)
  return {
    id: e.id, title: e.title, category: e.category, venueName: e.venue.name, city: e.venue.city, startsAt: e.startsAt,
    status: e.status, minPriceCents: Math.min(...prices), maxPriceCents: Math.max(...prices), imageUrl: e.imageUrl,
  }
}

const sum = (seats: Seat[]) => seats.reduce((total, s) => total + s.priceCents, 0)
const sold = (seats: Seat[]) => seats.filter((s) => s.status === 'SOLD')

function sales(e: EventDetail): EventSales {
  const seats = seatsOf(e)
  return {
    eventId: e.id, title: e.title, startsAt: e.startsAt, capacity: seats.length,
    sold: sold(seats).length, revenueCents: sum(sold(seats)),
  }
}

/** Spreads the simulated sales over two weeks. The visitor's own purchases count toward today. */
function daily(list: EventDetail[]): DailySales[] {
  const days = Array.from({ length: 14 }, (_, i) => {
    const date = new Date()
    date.setDate(date.getDate() - 13 + i)
    return { date: date.toLocaleDateString('en-CA'), tickets: 0, revenueCents: 0 }
  })
  const own = new Set(bookings().flatMap((b) => b.seats.map((s) => s.seatId)))
  for (const event of list) {
    const random = seeded(hash(event.id) + 1)
    for (const seat of seatsOf(event)) {
      const day = Math.floor(13.99 * (1 - random() ** 1.3))
      if (seat.status !== 'SOLD') continue
      const target = days[own.has(seat.id) ? 13 : day]!
      target.tickets++
      target.revenueCents += seat.priceCents
    }
  }
  return days
}

const published = () => events().filter((e) => e.status === 'PUBLISHED')

function newBooking(event: EventDetail, seats: Seat[]): Booking {
  const now = Date.now()
  return {
    id: crypto.randomUUID(),
    reference: crypto.randomUUID().slice(0, 8).toUpperCase(),
    eventId: event.id, eventTitle: event.title, venueName: event.venue.name, startsAt: event.startsAt,
    status: 'PENDING', createdAt: new Date(now).toISOString(), expiresAt: new Date(now + HOLD_MS).toISOString(),
    totalCents: sum(seats), currency: 'USD',
    seats: seats.map((s) => ({
      seatId: s.id, section: s.section, row: s.row, number: s.number, priceCents: s.priceCents,
      ticketCode: null, checkedInAt: null,
    })),
  }
}

const DECLINES: Record<string, string> = {
  pm_card_chargeDeclined: 'Your card was declined.',
  pm_card_chargeDeclinedInsufficientFunds: 'Your card has insufficient funds.',
}

/** The whole public API of the backend, answered in the browser by Mock Service Worker. */
export const handlers = [
  http.all('/api/*', async () => {
    expireOverdue()
    await delay(120 + Math.random() * 180)
  }),

  http.get('/api/events', ({ request }) => {
    const params = new URL(request.url).searchParams
    const words = (params.get('q') ?? '').toLowerCase().split(/\s+/).filter(Boolean)
    const category = params.get('category')
    const page = Number(params.get('page') ?? 0)
    const size = Number(params.get('size') ?? 12)
    const found = published()
      .filter((e) => !category || e.category === category)
      .filter((e) => words.every((w) => `${e.title} ${e.category} ${e.description}`.toLowerCase().includes(w)))
      .sort((a, b) => a.startsAt.localeCompare(b.startsAt))
    return HttpResponse.json({
      items: found.slice(page * size, (page + 1) * size).map(summary),
      page, totalPages: Math.ceil(found.length / size), totalItems: found.length,
    })
  }),
  http.get<{ id: string }>('/api/events/:id', ({ params }) => {
    const event = findEvent(params.id)
    return event?.status === 'PUBLISHED' ? HttpResponse.json(event) : notFound('Event')
  }),
  http.get('/api/venues', () => HttpResponse.json(VENUES)),
  http.get('/api/seat-maps/availability', ({ request }) => {
    const ids = (new URL(request.url).searchParams.get('eventIds') ?? '').split(',')
    return HttpResponse.json(
      ids.flatMap((eventId) => {
        const event = findEvent(eventId)
        if (!event) return []
        const seats = seatsOf(event)
        return [{ eventId, total: seats.length, available: seats.filter((s) => s.status === 'AVAILABLE').length }]
      }),
    )
  }),
  http.get<{ id: string }>('/api/seat-maps/:id', ({ params }) => {
    const event = findEvent(params.id)
    return HttpResponse.json(event ? seatsOf(event) : [])
  }),

  http.post('/api/bookings', async ({ request }) => {
    const { eventId, seatIds } = (await request.json()) as { eventId: string; seatIds: number[] }
    const event = findEvent(eventId)
    if (!event) return notFound('Event')
    const seats = seatsOf(event).filter((s) => seatIds.includes(s.id))
    const taken = seats.filter((s) => s.status !== 'AVAILABLE').map((s) => s.id)
    if (taken.length) return problem(409, 'SEATS_TAKEN', 'Someone else just took one of those seats', { seatIds: taken })
    const booking = newBooking(event, seats)
    addBooking(booking)
    setStatus(eventId, seatIds, 'HELD')
    return HttpResponse.json(booking, { status: 201 })
  }),
  http.get('/api/bookings', () => HttpResponse.json(bookings())),
  http.get<{ id: string }>('/api/bookings/:id', ({ params }) => {
    const booking = findBooking(params.id)
    return booking ? HttpResponse.json(booking) : notFound('Booking')
  }),
  http.delete<{ id: string }>('/api/bookings/:id', ({ params }) => {
    const booking = findBooking(params.id)
    if (!booking) return notFound('Booking')
    if (booking.seats.some((s) => s.checkedInAt)) {
      return problem(409, 'TICKET_USED', 'A ticket from this booking has already been used')
    }
    booking.status = 'CANCELLED'
    for (const seat of booking.seats) seat.ticketCode = null
    setStatus(booking.eventId, booking.seats.map((s) => s.seatId), 'AVAILABLE')
    save()
    return HttpResponse.json(booking)
  }),

  http.get('/api/payments/config', () => HttpResponse.json({ provider: 'simulated' })),
  http.post('/api/payments', async ({ request }) => {
    const { bookingId, paymentMethod } = (await request.json()) as { bookingId: string; paymentMethod: string }
    const booking = findBooking(bookingId)
    if (!booking) return notFound('Booking')
    if (booking.status !== 'PENDING') return problem(409, 'BOOKING_NOT_PAYABLE', 'Your hold on these seats has ended')
    await delay(700)
    const failureReason = DECLINES[paymentMethod] ?? null
    if (!failureReason) {
      booking.status = 'CONFIRMED'
      for (const seat of booking.seats) seat.ticketCode = crypto.randomUUID().replaceAll('-', '')
      setStatus(booking.eventId, booking.seats.map((s) => s.seatId), 'SOLD')
      save()
    }
    const payment: Payment = {
      id: crypto.randomUUID(), bookingId, status: failureReason ? 'FAILED' : 'SUCCEEDED',
      amountCents: booking.totalCents, currency: 'USD', redirectUrl: null, failureReason,
    }
    return HttpResponse.json(payment)
  }),

  http.get('/api/organizer/events', () => HttpResponse.json(events().map(summary))),
  http.post('/api/events', async ({ request }) => {
    const body = (await request.json()) as NewEvent
    if (Date.parse(body.startsAt) <= Date.now()) {
      return problem(400, 'VALIDATION_FAILED', 'Some fields are invalid', { fields: { startsAt: 'must be a future date' } })
    }
    const { venueId, ...rest } = body
    const event: EventDetail = {
      ...rest, id: crypto.randomUUID(), venue: VENUES.find((v) => v.id === venueId)!, organizerId: 'demo',
      organizerName: 'Demo Guest', status: 'DRAFT', imageUrl: null,
    }
    addEvent(event)
    return HttpResponse.json(event, { status: 201 })
  }),
  http.post<{ id: string }>('/api/events/:id/image', async ({ params, request }) => {
    const event = findEvent(params.id)
    if (!event) return notFound('Event')
    const file = (await request.formData()).get('file') as File
    // Lives as long as this tab, which is all the demo needs.
    event.imageUrl = URL.createObjectURL(file)
    return HttpResponse.json(event)
  }),
  http.post<{ id: string }>('/api/events/:id/publish', ({ params }) => {
    const event = findEvent(params.id)
    if (!event) return notFound('Event')
    event.status = 'PUBLISHED'
    save()
    return HttpResponse.json(event)
  }),

  http.get('/api/analytics/overview', () => {
    const rows = published().map(sales)
    const total = (key: 'revenueCents' | 'sold' | 'capacity') => rows.reduce((n, r) => n + r[key], 0)
    const overview: Overview = {
      revenueCents: total('revenueCents'), ticketsSold: total('sold'), capacity: total('capacity'),
      daily: daily(published()), events: rows,
    }
    return HttpResponse.json(overview)
  }),
  http.get<{ id: string }>('/api/analytics/events/:id', ({ params }) => {
    const event = findEvent(params.id)
    if (!event) return notFound('Event')
    const seats = seatsOf(event)
    const report: EventReport = {
      summary: sales(event),
      checkedIn: bookings().filter((b) => b.eventId === event.id).flatMap((b) => b.seats).filter((s) => s.checkedInAt).length,
      daily: daily([event]),
      sections: event.venue.sections.map((section) => {
        const own = seats.filter((s) => s.section === section.code)
        return {
          code: section.code, name: section.name, capacity: own.length, sold: sold(own).length,
          held: own.filter((s) => s.status === 'HELD').length, revenueCents: sum(sold(own)),
        }
      }),
    }
    return HttpResponse.json(report)
  }),
  http.post<{ code: string }>('/api/tickets/:code/check-in', ({ params }) => {
    for (const booking of bookings()) {
      const seat = booking.seats.find((s) => s.ticketCode === params.code)
      if (!seat) continue
      if (seat.checkedInAt) return problem(409, 'ALREADY_CHECKED_IN', 'This ticket was already used')
      seat.checkedInAt = new Date().toISOString()
      save()
      const section = findEvent(booking.eventId)?.venue.sections.find((s) => s.code === seat.section)?.name
      const admission: Admission = {
        attendee: 'Demo Guest', eventTitle: booking.eventTitle, section: section ?? seat.section, row: seat.row,
        number: seat.number, checkedInAt: seat.checkedInAt,
      }
      return HttpResponse.json(admission)
    }
    return notFound('Ticket')
  }),
]
