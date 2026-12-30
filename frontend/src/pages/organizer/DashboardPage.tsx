import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router'
import { DailyRevenue, FillMeter, Stat } from '../../components/charts'
import { Button, FormError, LinkButton, LoadFailed, Loading, Panel } from '../../components/ui'
import { api } from '../../lib/api'
import { count, dayAndTime, money, percent } from '../../lib/format'

export default function DashboardPage() {
  const queries = useQueryClient()
  const overview = useQuery({ queryKey: ['overview'], queryFn: api.overview, refetchInterval: 10_000 })
  const events = useQuery({ queryKey: ['my-events'], queryFn: api.myEvents })
  const publish = useMutation({
    mutationFn: api.publishEvent,
    onSuccess: () => queries.invalidateQueries(),
  })

  if (overview.isPending) return <Loading label="Loading your sales" />
  if (overview.isError) return <LoadFailed error={overview.error} retry={() => void overview.refetch()} />
  const { revenueCents, ticketsSold, capacity, daily, events: sales } = overview.data
  const drafts = events.data?.filter((e) => e.status === 'DRAFT') ?? []

  return (
    <>
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="wide mr-auto text-3xl">Your sales</h1>
        <LinkButton to="/organizer/check-in" look="secondary">
          Check in guests
        </LinkButton>
        <LinkButton to="/organizer/events/new">Create event</LinkButton>
      </div>

      <div className="mt-6 grid gap-4 sm:grid-cols-3">
        <Stat label="Revenue" value={money(revenueCents)} />
        <Stat label="Tickets sold" value={count(ticketsSold)} />
        <Stat label="Seats filled" value={percent(ticketsSold, capacity)} note={`${count(capacity - ticketsSold)} still to sell`} />
      </div>
      <div className="mt-4">
        <DailyRevenue data={daily} />
      </div>

      {drafts.length > 0 && (
        <Panel className="mt-4">
          <h2 className="font-semibold">Drafts</h2>
          <ul className="mt-2 divide-y divide-line">
            {drafts.map((e) => (
              <li key={e.id} className="flex flex-wrap items-center gap-3 py-3">
                <span className="flex-1 basis-60">
                  {e.title} <span className="block text-sm text-ink-2">{dayAndTime(e.startsAt)}</span>
                </span>
                <Button look="secondary" busy={publish.isPending && publish.variables === e.id} onClick={() => publish.mutate(e.id)}>
                  Put on sale
                </Button>
              </li>
            ))}
          </ul>
          {publish.error && <FormError>{publish.error.message}</FormError>}
        </Panel>
      )}

      <Panel className="mt-4">
        <h2 className="font-semibold">Events on sale</h2>
        {sales.length === 0 ? (
          <p className="mt-2 text-ink-2">Nothing on sale yet. Create an event to start selling.</p>
        ) : (
          <ul className="mt-2 divide-y divide-line">
            {sales.map((e) => (
              <li key={e.eventId} className="grid items-center gap-x-6 gap-y-2 py-3 sm:grid-cols-[minmax(0,1fr)_minmax(0,16rem)_6rem]">
                <span>
                  <Link to={`/organizer/events/${e.eventId}`} className="font-semibold hover:underline">
                    {e.title}
                  </Link>
                  <span className="block text-sm text-ink-2">{dayAndTime(e.startsAt)}</span>
                </span>
                <FillMeter sold={e.sold} capacity={e.capacity} />
                <span className="font-semibold tabular-nums sm:text-right">{money(e.revenueCents)}</span>
              </li>
            ))}
          </ul>
        )}
      </Panel>
    </>
  )
}
