import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { DailyRevenue, FillMeter, Stat } from '../../components/charts'
import { LinkButton, LoadFailed, Loading, Panel } from '../../components/ui'
import { api } from '../../lib/api'
import { count, fullDate, money, percent } from '../../lib/format'

export default function ReportPage() {
  const id = useParams().id!
  const report = useQuery({ queryKey: ['report', id], queryFn: () => api.report(id), refetchInterval: 5000 })
  if (report.isPending) return <Loading label="Loading the report" />
  if (report.isError) return <LoadFailed error={report.error} retry={() => void report.refetch()} />
  const { summary, sections, daily, checkedIn } = report.data
  const held = sections.reduce((n, s) => n + s.held, 0)
  return (
    <>
      <Link to="/organizer" className="text-sm font-semibold text-ink-2 hover:text-ink">
        All events
      </Link>
      <div className="mt-1 flex flex-wrap items-center gap-3">
        <div className="mr-auto">
          <h1 className="wide text-3xl">{summary.title}</h1>
          <p className="mt-1 text-ink-2">{fullDate(summary.startsAt)}</p>
        </div>
        <LinkButton to={`/events/${id}`} look="secondary">
          Open live seat map
        </LinkButton>
      </div>
      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat label="Revenue" value={money(summary.revenueCents)} />
        <Stat label="Seats filled" value={percent(summary.sold, summary.capacity)} note={`${count(summary.sold)} of ${count(summary.capacity)}`} />
        <Stat label="In checkout now" value={count(held)} />
        <Stat label="Checked in" value={count(checkedIn)} />
      </div>
      <div className="mt-4 grid items-start gap-4 lg:grid-cols-2">
        <DailyRevenue data={daily} />
        <Panel>
          <h2 className="font-semibold">Seats sold by section</h2>
          <ul className="mt-2 divide-y divide-line">
            {sections.map((s) => (
              <li key={s.code} className="grid grid-cols-[minmax(0,1fr)_auto] gap-x-4 gap-y-1 py-3">
                <span className="font-semibold">{s.name}</span>
                <span className="tabular-nums">{money(s.revenueCents)}</span>
                <span className="col-span-2">
                  <FillMeter sold={s.sold} capacity={s.capacity} />
                </span>
              </li>
            ))}
          </ul>
        </Panel>
      </div>
    </>
  )
}
