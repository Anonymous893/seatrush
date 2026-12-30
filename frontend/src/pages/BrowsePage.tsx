import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Search } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { Poster } from '../components/Poster'
import { Button, LoadFailed, Loading, Notice } from '../components/ui'
import { api } from '../lib/api'
import { categoryName, count, dayAndTime, money } from '../lib/format'
import { CATEGORIES, type Availability, type Category, type EventSummary } from '../lib/types'

export function BrowsePage() {
  // Search lives in the URL so results can be shared and the back button works.
  const [params, setParams] = useSearchParams()
  const q = params.get('q') ?? ''
  const category = (params.get('category') ?? '') as Category | ''
  const page = Number(params.get('page') ?? 0)
  const [text, setText] = useState(q)

  const update = (changes: Record<string, string>, replace = false) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        for (const [key, value] of Object.entries({ page: '', ...changes })) {
          if (value) next.set(key, value)
          else next.delete(key)
        }
        return next
      },
      { replace, preventScrollReset: true },
    )

  useEffect(() => {
    if (text === q) return
    const timer = setTimeout(() => update({ q: text }, true), 300)
    return () => clearTimeout(timer)
  })

  const events = useQuery({
    queryKey: ['events', q, category, page],
    queryFn: () => api.events(q, category, page),
    placeholderData: keepPreviousData,
  })
  const ids = events.data?.items.map((e) => e.id) ?? []
  const availability = useQuery({
    queryKey: ['availability', ids],
    queryFn: () => api.availability(ids),
    enabled: ids.length > 0,
    refetchInterval: 20_000,
  })

  const clear = () => {
    setText('')
    setParams({})
  }

  return (
    <>
      <h1 className="wide text-3xl sm:text-5xl">Find your seat</h1>
      <div className="mt-5 flex flex-col gap-3 lg:flex-row lg:items-center">
        <label className="relative block lg:w-96">
          <span className="sr-only">Search events</span>
          <Search className="pointer-events-none absolute left-3 top-1/2 size-5 -translate-y-1/2 text-ink-3" aria-hidden />
          <input
            type="search"
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder="Search by name or topic"
            className="min-h-11 w-full rounded-lg bg-paper pl-10 pr-3 ring-1 ring-inset ring-line placeholder:text-ink-3"
          />
        </label>
        <div className="-mx-4 flex gap-2 overflow-x-auto px-4 py-1 sm:mx-0 sm:flex-wrap sm:px-0" role="group" aria-label="Category">
          {(['', ...CATEGORIES] as const).map((c) => (
            <button
              key={c}
              type="button"
              aria-pressed={category === c}
              onClick={() => update({ category: c })}
              className="min-h-11 shrink-0 rounded-lg px-4 font-semibold text-ink-2 ring-1 ring-inset ring-line hover:ring-ink-3 aria-pressed:bg-ink aria-pressed:text-white aria-pressed:ring-ink"
            >
              {c ? categoryName(c) : 'All'}
            </button>
          ))}
        </div>
      </div>

      {events.isPending ? (
        <Loading label="Loading events" />
      ) : events.isError ? (
        <LoadFailed error={events.error} retry={() => void events.refetch()} />
      ) : events.data.items.length === 0 ? (
        <Notice title="No events match" action={{ onClick: clear, label: 'Clear search' }}>
          Try a broader word or another category.
        </Notice>
      ) : (
        <>
          <ul className={`mt-7 grid gap-x-5 gap-y-8 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 ${events.isPlaceholderData ? 'opacity-60' : ''}`}>
            {events.data.items.map((event) => (
              <EventCard key={event.id} event={event} seats={availability.data?.find((a) => a.eventId === event.id)} />
            ))}
          </ul>
          {events.data.totalPages > 1 && (
            <nav aria-label="Pages" className="mt-10 flex items-center justify-center gap-4">
              <Button look="secondary" disabled={page === 0} onClick={() => update({ page: page > 1 ? String(page - 1) : '' })}>
                Previous
              </Button>
              <span className="tabular-nums text-ink-2">
                {page + 1} of {events.data.totalPages}
              </span>
              <Button look="secondary" disabled={page + 1 >= events.data.totalPages} onClick={() => update({ page: String(page + 1) })}>
                Next
              </Button>
            </nav>
          )}
        </>
      )}
    </>
  )
}

function EventCard({ event, seats }: { event: EventSummary; seats?: Availability }) {
  const left = seats?.available
  const low = seats !== undefined && seats.available < seats.total * 0.35
  return (
    <li className="group relative flex flex-col">
      <Poster id={event.id} category={event.category} imageUrl={event.imageUrl} className="aspect-[31/18] w-full rounded-xl" />
      <h2 className="wide mt-3 text-lg leading-tight">
        <Link to={`/events/${event.id}`} className="after:absolute after:inset-0 group-hover:underline">
          {event.title}
        </Link>
      </h2>
      <p className="mt-1.5 text-sm font-semibold">{dayAndTime(event.startsAt)}</p>
      <p className="text-sm text-ink-2">
        {event.venueName}, {event.city}
      </p>
      <p className="mt-1.5 text-sm">
        From <span className="font-semibold">{money(event.minPriceCents)}</span>
        {left !== undefined && (
          <span className={low ? 'font-semibold text-flare-ink' : 'text-ink-2'}>
            {' · '}
            {left === 0 ? 'Sold out' : `${count(left)} seats left`}
          </span>
        )}
      </p>
    </li>
  )
}
