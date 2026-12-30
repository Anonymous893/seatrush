export const CATEGORIES = ['MUSIC', 'SPORTS', 'THEATER', 'COMEDY', 'TECH', 'COMMUNITY'] as const
export type Category = (typeof CATEGORIES)[number]
export type SeatStatus = 'AVAILABLE' | 'HELD' | 'SOLD'
export type BookingStatus = 'PENDING' | 'CONFIRMED' | 'EXPIRED' | 'CANCELLED'

export interface Page<T> {
  items: T[]
  page: number
  totalPages: number
  totalItems: number
}

export interface EventSummary {
  id: string
  title: string
  category: Category
  venueName: string
  city: string
  startsAt: string
  status: 'DRAFT' | 'PUBLISHED'
  minPriceCents: number
  maxPriceCents: number
  imageUrl: string | null
}

export interface Section {
  code: string
  name: string
  tier: number
  rows: number
  seatsPerRow: number
  innerRadius: number
  startAngle: number
  endAngle: number
}

export interface Venue {
  id: string
  name: string
  city: string
  address: string
  capacity: number
  sections: Section[]
}

export interface EventDetail {
  id: string
  title: string
  description: string
  category: Category
  venue: Venue
  organizerId: string
  organizerName: string
  startsAt: string
  status: 'DRAFT' | 'PUBLISHED'
  prices: Record<string, number>
  imageUrl: string | null
}

export interface Seat {
  id: number
  section: string
  row: string
  number: number
  priceCents: number
  status: SeatStatus
}

export interface SeatsChanged {
  eventId: string
  seatIds: number[]
  status: SeatStatus
}

export interface Availability {
  eventId: string
  total: number
  available: number
}

export interface BookingSeat {
  seatId: number
  section: string
  row: string
  number: number
  priceCents: number
  ticketCode: string | null
  checkedInAt: string | null
}

export interface Booking {
  id: string
  reference: string
  eventId: string
  eventTitle: string
  venueName: string
  startsAt: string
  status: BookingStatus
  createdAt: string
  expiresAt: string
  totalCents: number
  currency: string
  seats: BookingSeat[]
}

export interface Payment {
  id: string
  bookingId: string
  status: 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | 'REFUNDED'
  amountCents: number
  currency: string
  redirectUrl: string | null
  failureReason: string | null
}

export interface NewEvent {
  title: string
  description: string
  category: Category
  venueId: string
  startsAt: string
  prices: Record<string, number>
}

export interface DailySales {
  date: string
  tickets: number
  revenueCents: number
}

export interface EventSales {
  eventId: string
  title: string
  startsAt: string
  capacity: number
  sold: number
  revenueCents: number
}

export interface SectionSales {
  code: string
  name: string
  capacity: number
  sold: number
  held: number
  revenueCents: number
}

export interface Overview {
  revenueCents: number
  ticketsSold: number
  capacity: number
  daily: DailySales[]
  events: EventSales[]
}

export interface EventReport {
  summary: EventSales
  checkedIn: number
  daily: DailySales[]
  sections: SectionSales[]
}

export interface Admission {
  attendee: string
  eventTitle: string
  section: string
  row: string
  number: number
  checkedInAt: string
}
