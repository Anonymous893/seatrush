import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState, type FormEvent, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { SeatMap } from '../../components/SeatMap'
import { Button, FormError, LoadFailed, Loading, Panel } from '../../components/ui'
import { api, ApiError } from '../../lib/api'
import { categoryName, count, money } from '../../lib/format'
import { placeSeats } from '../../lib/seating'
import { CATEGORIES, type Category, type NewEvent, type Seat, type Venue } from '../../lib/types'

const field = 'mt-1 block min-h-11 w-full rounded-lg bg-paper px-3 py-2 font-normal ring-1 ring-inset ring-line'
const nothing = new Set<number>()
const suggestedPrice: Record<number, string> = { 1: '120', 2: '80', 3: '45', 4: '25' }

function emptyHouse(venue: Venue, prices: Record<string, string>): Seat[] {
  let id = 0
  return venue.sections.flatMap((s) =>
    Array.from({ length: s.rows * s.seatsPerRow }, (_, i) => ({
      id: ++id,
      section: s.code,
      row: String.fromCharCode(65 + Math.floor(i / s.seatsPerRow)),
      number: (i % s.seatsPerRow) + 1,
      priceCents: Math.round(Number(prices[s.code] ?? 0) * 100),
      status: 'AVAILABLE' as const,
    })),
  )
}

export default function NewEventPage() {
  const venues = useQuery({ queryKey: ['venues'], queryFn: api.venues, staleTime: Infinity })
  if (venues.isPending) return <Loading label="Loading venues" />
  if (venues.isError) return <LoadFailed error={venues.error} retry={() => void venues.refetch()} />
  return <EventForm venues={venues.data} />
}

function EventForm({ venues }: { venues: Venue[] }) {
  const navigate = useNavigate()
  const queries = useQueryClient()
  const [venueId, setVenueId] = useState(venues[0]!.id)
  const [edited, setEdited] = useState<Record<string, string>>({})
  const venue = venues.find((v) => v.id === venueId)!
  const prices = useMemo(
    () => Object.fromEntries(venue.sections.map((s) => [s.code, edited[s.code] ?? suggestedPrice[s.tier] ?? '25'])),
    [venue, edited],
  )
  const seats = useMemo(() => placeSeats(emptyHouse(venue, prices), venue.sections), [venue, prices])
  const potential = seats.reduce((sum, s) => sum + s.priceCents, 0)

  const create = useMutation({
    mutationFn: async ({ event, image, publish }: { event: NewEvent; image: File | null; publish: boolean }) => {
      const created = await api.createEvent(event)
      if (image) await api.uploadImage(created.id, image)
      if (publish) await api.publishEvent(created.id)
      return { id: created.id, publish }
    },
    onSuccess: ({ id, publish }) => {
      void queries.invalidateQueries()
      void navigate(publish ? `/events/${id}` : '/organizer')
    },
    onError: () => void queries.invalidateQueries({ queryKey: ['my-events'] }),
  })
  const fieldErrors = create.error instanceof ApiError ? (create.error.details.fields as Record<string, string> | undefined) : undefined

  function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    const submitter = (e.nativeEvent as SubmitEvent).submitter as HTMLButtonElement | null
    const image = form.get('image') as File
    create.mutate({
      publish: submitter?.value !== 'draft',
      image: image.size > 0 ? image : null,
      event: {
        title: String(form.get('title')),
        description: String(form.get('description')),
        category: form.get('category') as Category,
        venueId,
        startsAt: new Date(String(form.get('startsAt'))).toISOString(),
        prices: Object.fromEntries(Object.entries(prices).map(([code, p]) => [code, Math.round(Number(p) * 100)])),
      },
    })
  }

  return (
    <>
      <h1 className="wide text-3xl">Create an event</h1>
      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <form onSubmit={submit}>
          <Panel className="space-y-4">
            <Labeled label="Name" error={fieldErrors?.title}>
              <input name="title" required maxLength={120} className={field} />
            </Labeled>
            <Labeled label="Description" error={fieldErrors?.description}>
              <textarea name="description" required maxLength={4000} rows={4} className={field} />
            </Labeled>
            <div className="grid gap-4 sm:grid-cols-2">
              <Labeled label="Category">
                <select name="category" className={field}>
                  {CATEGORIES.map((c) => (
                    <option key={c} value={c}>
                      {categoryName(c)}
                    </option>
                  ))}
                </select>
              </Labeled>
              <Labeled label="Starts at" error={fieldErrors?.startsAt}>
                <input name="startsAt" type="datetime-local" required className={field} />
              </Labeled>
            </div>
            <Labeled label="Image (optional, PNG, JPEG or WebP)">
              <input name="image" type="file" accept="image/png,image/jpeg,image/webp" className={field} />
            </Labeled>
            <Labeled label="Venue">
              <select value={venueId} onChange={(e) => setVenueId(e.target.value)} className={field}>
                {venues.map((v) => (
                  <option key={v.id} value={v.id}>
                    {v.name} ({count(v.capacity)} seats)
                  </option>
                ))}
              </select>
            </Labeled>
            <fieldset>
              <legend className="font-semibold">Price per seat, in dollars</legend>
              <div className="mt-2 grid gap-3 sm:grid-cols-2">
                {venue.sections.map((s) => (
                  <label key={s.code} className="flex items-center gap-3">
                    <span className="flex-1">{s.name}</span>
                    <input
                      type="number"
                      min="1"
                      step="0.01"
                      required
                      value={prices[s.code]}
                      onChange={(e) => setEdited({ ...edited, [s.code]: e.target.value })}
                      className="min-h-11 w-28 rounded-lg px-3 tabular-nums ring-1 ring-inset ring-line"
                    />
                  </label>
                ))}
              </div>
            </fieldset>
            {create.error && <FormError>{create.error.message}</FormError>}
            <div className="flex flex-wrap gap-3">
              <Button type="submit" value="publish" className="flex-1" busy={create.isPending}>
                Put on sale
              </Button>
              <Button type="submit" value="draft" look="secondary" disabled={create.isPending}>
                Save as draft
              </Button>
            </div>
          </Panel>
        </form>
        <div>
          <SeatMap key={venueId} seats={seats} sections={venue.sections} selected={nothing} flashes={[]} onToggle={() => {}} />
          <p className="mt-3 text-ink-2">
            A sold-out house brings in <span className="font-semibold text-ink">{money(potential)}</span>.
          </p>
        </div>
      </div>
    </>
  )
}

function Labeled({ label, error, children }: { label: string; error?: string; children: ReactNode }) {
  return (
    <label className="block font-semibold">
      {label}
      {children}
      {error && <span className="mt-1 block text-sm font-medium text-flare-ink">{error}</span>}
    </label>
  )
}
