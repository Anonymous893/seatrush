import type {
  Admission,
  Availability,
  Booking,
  Category,
  EventDetail,
  EventReport,
  EventSummary,
  NewEvent,
  Overview,
  Page,
  Payment,
  Seat,
  Venue,
} from './types'

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly details: Record<string, unknown> = {},
  ) {
    super(message)
  }
}

let readToken: () => string | undefined = () => undefined

/** The auth provider registers itself here, so requests always carry the latest access token. */
export function setTokenSource(source: () => string | undefined) {
  readToken = source
}

async function request<T>(path: string, init: { method?: string; body?: unknown; key?: string } = {}): Promise<T> {
  const headers = new Headers()
  const token = readToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (init.key) headers.set('Idempotency-Key', init.key)
  const isForm = init.body instanceof FormData
  if (init.body && !isForm) headers.set('Content-Type', 'application/json')

  let response: Response
  try {
    response = await fetch(`/api${path}`, {
      method: init.method ?? 'GET',
      headers,
      body: isForm ? (init.body as FormData) : init.body ? JSON.stringify(init.body) : undefined,
    })
  } catch {
    throw new ApiError(0, 'OFFLINE', 'SeatRush cannot be reached. Check your connection and try again.')
  }
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as Record<string, unknown>
    const fallback =
      response.status === 429
        ? 'You are going a little too fast. Wait a few seconds and try again.'
        : response.status === 401
          ? 'Your session has ended. Sign in again.'
          : 'Something went wrong on our side. Try again in a moment.'
    throw new ApiError(response.status, String(problem.code ?? 'UNKNOWN'), String(problem.detail ?? fallback), problem)
  }
  return (await response.json()) as T
}

export const api = {
  events: (q: string, category: Category | '', page: number) => {
    const params = new URLSearchParams({ q, page: String(page), size: '12' })
    if (category) params.set('category', category)
    return request<Page<EventSummary>>(`/events?${params}`)
  },
  event: (id: string) => request<EventDetail>(`/events/${id}`),
  venues: () => request<Venue[]>('/venues'),
  seatMap: (eventId: string) => request<Seat[]>(`/seat-maps/${eventId}`),
  availability: (ids: string[]) => request<Availability[]>(`/seat-maps/availability?eventIds=${ids.join(',')}`),

  hold: (eventId: string, seatIds: number[], key: string) =>
    request<Booking>('/bookings', { method: 'POST', body: { eventId, seatIds }, key }),
  bookings: () => request<Booking[]>('/bookings'),
  booking: (id: string) => request<Booking>(`/bookings/${id}`),
  cancelBooking: (id: string) => request<Booking>(`/bookings/${id}`, { method: 'DELETE' }),
  paymentConfig: () => request<{ provider: string }>('/payments/config'),
  pay: (bookingId: string, paymentMethod: string, key: string) =>
    request<Payment>('/payments', { method: 'POST', body: { bookingId, paymentMethod }, key }),

  myEvents: () => request<EventSummary[]>('/organizer/events'),
  createEvent: (event: NewEvent) => request<EventDetail>('/events', { method: 'POST', body: event }),
  uploadImage: (id: string, file: File) => {
    const body = new FormData()
    body.set('file', file)
    return request<EventDetail>(`/events/${id}/image`, { method: 'POST', body })
  },
  publishEvent: (id: string) => request<EventDetail>(`/events/${id}/publish`, { method: 'POST' }),
  overview: () => request<Overview>('/analytics/overview'),
  report: (id: string) => request<EventReport>(`/analytics/events/${id}`),
  checkIn: (code: string) => request<Admission>(`/tickets/${encodeURIComponent(code)}/check-in`, { method: 'POST' }),
}
