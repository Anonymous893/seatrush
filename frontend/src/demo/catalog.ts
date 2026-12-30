import type { Category, EventDetail, Venue } from '../lib/types'
import { seeded } from './random'

const section = (
  code: string, name: string, tier: number, rows: number, seatsPerRow: number,
  innerRadius: number, startAngle: number, endAngle: number,
) => ({ code, name, tier, rows, seatsPerRow, innerRadius, startAngle, endAngle })

/** The same three venues that event-service creates in V1__catalog.sql. */
export const VENUES: Venue[] = [
  {
    id: '0b8f6c1e-0000-4000-8000-000000000001', name: 'Riverside Amphitheater', city: 'College Park, MD', address: '100 River Road', capacity: 0,
    sections: [
      section('PIT', 'Pit', 1, 5, 18, 165, 35, 145),
      section('ORL', 'Orchestra Left', 2, 8, 10, 285, 20, 62),
      section('ORC', 'Orchestra Center', 2, 8, 12, 285, 66, 114),
      section('ORR', 'Orchestra Right', 2, 8, 10, 285, 118, 160),
      section('LWN', 'Terrace', 3, 5, 46, 470, 22, 158),
    ],
  },
  {
    id: '0b8f6c1e-0000-4000-8000-000000000002', name: 'Black Box Theater', city: 'College Park, MD', address: '8270 Alumni Drive', capacity: 0,
    sections: [section('FRT', 'Front', 1, 4, 14, 150, 35, 145), section('BCK', 'Back', 2, 5, 20, 260, 32, 148)],
  },
  {
    id: '0b8f6c1e-0000-4000-8000-000000000003', name: 'Grand Memorial Hall', city: 'Washington, DC', address: '1 Memorial Plaza', capacity: 0,
    sections: [
      section('VIP', 'VIP Floor', 1, 4, 18, 165, 35, 145),
      section('FLL', 'Floor Left', 2, 7, 10, 265, 18, 62),
      section('FLC', 'Floor Center', 2, 7, 12, 265, 66, 114),
      section('FLR', 'Floor Right', 2, 7, 10, 265, 118, 162),
      section('MZL', 'Mezzanine Left', 3, 6, 22, 430, 18, 88),
      section('MZR', 'Mezzanine Right', 3, 6, 22, 430, 92, 162),
      section('BAL', 'Balcony', 4, 4, 56, 575, 22, 158),
    ],
  },
].map((v) => ({ ...v, capacity: v.sections.reduce((n, s) => n + s.rows * s.seatsPerRow, 0) }))

const SHOWS: [Category, string, string, number][] = [
  ['MUSIC', 'Velvet Static', 'Two sets of synth-heavy dream pop with a full string section.', 2],
  ['SPORTS', 'Terps vs. Harbor City', 'A rivalry game with everything on the line. Doors open 90 minutes early.', 0],
  ['THEATER', 'The Lighthouse Keeps', 'A storm, a stranger and a very old secret. Two hours with one intermission.', 1],
  ['COMEDY', 'Dana Okafor: Mostly Kidding', 'An hour of brand new stand-up, plus two surprise openers.', 1],
  ['TECH', 'Backpressure Conf', 'A day of talks from engineers who keep big systems standing.', 0],
  ['COMMUNITY', 'Lantern Night Market', 'Local food, live music and makers from around the neighborhood.', 0],
  ['MUSIC', 'Copper Canyon Revival', 'Three-part harmonies, one pedal steel and a lot of dust.', 0],
  ['SPORTS', 'Capital Fencing Finals', 'Eight finalists, three weapons and one trophy.', 1],
  ['THEATER', 'Twelve Angry Interns', 'A deadlocked meeting. No windows. Nobody can leave.', 1],
  ['COMEDY', 'The Improvised Commute', 'Your worst trip to work, performed back to you by professionals.', 1],
  ['TECH', 'Launch Night', 'Student teams demo what they built this semester. Judges are kind. Mostly.', 1],
  ['COMMUNITY', 'Spring Lantern Parade', 'Bring something that glows. We bring the drums.', 0],
  ['MUSIC', 'Night Bus Orchestra', 'Forty players, one conductor and the last bus home.', 2],
  ['MUSIC', 'Paper Satellites', 'Loud guitars and quiet verses from the band that sold out spring.', 0],
  ['THEATER', 'A Map of Small Hours', 'Four strangers share one kitchen for one night.', 1],
  ['COMEDY', 'Late Fees', 'Three comics who still owe the library money.', 1],
]

export function demoEvents(): EventDetail[] {
  const random = seeded(7)
  const day = new Date()
  day.setHours(0, 0, 0, 0)
  return SHOWS.map(([category, title, description, venueIndex], i) => {
    const venue = VENUES[venueIndex]!
    const base = 1500 + 500 * Math.floor(random() * 5)
    const startsAt = new Date(day)
    startsAt.setDate(day.getDate() + 3 + i * 3)
    startsAt.setHours(i % 2 ? 20 : 19, i % 2 ? 0 : 30)
    return {
      id: `de300000-0000-4000-8000-${String(i + 1).padStart(12, '0')}`,
      title, description, category, venue,
      organizerId: 'demo', organizerName: 'Demo Guest',
      startsAt: startsAt.toISOString(), status: 'PUBLISHED' as const,
      prices: Object.fromEntries(venue.sections.map((s) => [s.code, base * (5 - s.tier)])),
      imageUrl: null,
    }
  })
}
