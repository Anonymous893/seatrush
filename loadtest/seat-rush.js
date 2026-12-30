import http from 'k6/http'
import exec from 'k6/execution'
import { check } from 'k6'
import { Counter, Trend } from 'k6/metrics'

/**
 * An on-sale rush: every virtual user fights over the same small block of seats at the same moment.
 * The test fails if any seat ends up in more than one successful booking.
 */
const BASE = __ENV.BASE_URL || 'http://localhost:8080'
const TOKEN_URL = __ENV.TOKEN_URL || 'http://localhost:8180/realms/seatrush/protocol/openid-connect/token'
const VUS = Number(__ENV.VUS || 1000)
const ACCOUNTS = 100
const HOT_SEATS = 50
const ATTEMPTS = 5

const won = new Counter('seats_won')
const lost = new Counter('seats_lost')
const doubleSold = new Counter('double_sold_seats')
const holdTime = new Trend('hold_duration', true)

// Losing a race is a correct answer, so 409 does not count as a failed request.
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409))

export const options = {
  setupTimeout: '120s',
  scenarios: {
    rush: { executor: 'per-vu-iterations', vus: VUS, iterations: ATTEMPTS, maxDuration: '3m' },
  },
  thresholds: {
    double_sold_seats: ['count==0'],
    http_req_failed: ['rate<0.01'],
    // Generous on purpose: k6, the database, Kafka and every service share one machine here.
    hold_duration: ['p(95)<5000'],
  },
}

export function setup() {
  const tokens = []
  for (let i = 1; i <= ACCOUNTS; i++) {
    const login = http.post(TOKEN_URL, {
      grant_type: 'password', client_id: 'seatrush-loadtest', username: `buyer${i}`, password: 'password',
      scope: 'openid profile email',
    })
    if (login.status !== 200) exec.test.abort(`Could not sign in buyer${i}: ${login.status} ${login.body}`)
    tokens.push(login.json('access_token'))
  }
  // Use the event with the most open seats, so the test can be repeated.
  const events = http.get(`${BASE}/api/events?size=50`).json('items')
  const availability = http.get(`${BASE}/api/seat-maps/availability?eventIds=${events.map((e) => e.id).join(',')}`).json()
  const eventId = availability.sort((a, b) => b.available - a.available)[0].eventId
  const seats = http.get(`${BASE}/api/seat-maps/${eventId}`).json()
    .filter((s) => s.status === 'AVAILABLE').slice(0, HOT_SEATS).map((s) => s.id)
  console.log(`${VUS} buyers, ${ATTEMPTS} attempts each, ${seats.length} seats of event ${eventId}`)
  return { tokens, eventId, seats }
}

export default function ({ tokens, eventId, seats }) {
  const seat = seats[Math.floor(Math.random() * seats.length)]
  const response = http.post(`${BASE}/api/bookings`, JSON.stringify({ eventId, seatIds: [seat] }), {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${tokens[exec.vu.idInTest % tokens.length]}`,
      'Idempotency-Key': `${exec.vu.idInTest}-${exec.vu.iterationInScenario}-${Date.now()}`,
    },
  })
  holdTime.add(response.timings.duration)
  check(response, { 'won or lost cleanly': (r) => r.status === 201 || r.status === 409 })
  if (response.status === 201) won.add(1)
  if (response.status === 409) lost.add(1)
}

/** Asks the API what each buyer really holds, instead of trusting the counters above. */
export function teardown({ tokens, eventId, seats }) {
  const hot = new Set(seats)
  const owners = new Map()
  for (const token of tokens) {
    const headers = { Authorization: `Bearer ${token}` }
    for (const booking of http.get(`${BASE}/api/bookings`, { headers }).json()) {
      if (booking.eventId !== eventId || !['PENDING', 'CONFIRMED'].includes(booking.status)) continue
      for (const seat of booking.seats) {
        if (hot.has(seat.seatId)) owners.set(seat.seatId, (owners.get(seat.seatId) || 0) + 1)
      }
    }
  }
  const doubles = [...owners.values()].filter((n) => n > 1).length
  doubleSold.add(doubles)
  console.log(`${owners.size} of ${seats.length} seats sold, ${doubles} sold twice`)
}
