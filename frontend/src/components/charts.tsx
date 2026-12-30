import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { count, money, percent, shortDay } from '../lib/format'
import type { DailySales } from '../lib/types'
import { Panel } from './ui'

export function Stat({ label, value, note }: { label: string; value: string; note?: string }) {
  return (
    <div className="rounded-xl bg-paper p-5 ring-1 ring-line">
      <p className="text-sm text-ink-2">{label}</p>
      <p className="wide mt-1 text-3xl">{value}</p>
      {note && <p className="mt-1 text-sm text-ink-2">{note}</p>}
    </div>
  )
}

export function DailyRevenue({ data }: { data: DailySales[] }) {
  return (
    <Panel>
      <h2 className="font-semibold">Revenue per day, last 14 days</h2>
      <div className="mt-4 h-64" aria-hidden>
        <ResponsiveContainer>
          <BarChart data={data} margin={{ top: 4, right: 0, bottom: 0, left: 0 }}>
            <CartesianGrid vertical={false} stroke="var(--color-line)" />
            <XAxis dataKey="date" tickFormatter={shortDay} tickLine={false} axisLine={{ stroke: 'var(--color-line)' }} tick={{ fill: 'var(--color-ink-2)', fontSize: 12 }} minTickGap={20} />
            <YAxis tickFormatter={(v: number) => money(v)} tickLine={false} axisLine={false} width={64} tick={{ fill: 'var(--color-ink-2)', fontSize: 12 }} />
            <Tooltip cursor={{ fill: 'var(--color-wash)' }} content={<DayTip />} />
            <Bar dataKey="revenueCents" fill="var(--color-tier-2)" radius={[4, 4, 0, 0]} maxBarSize={28} isAnimationActive={false} />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <details className="mt-3 text-sm">
        <summary className="cursor-pointer text-ink-2">Show as a table</summary>
        <table className="mt-2 w-full text-left tabular-nums">
          <thead className="text-ink-2">
            <tr>
              <th className="py-1 font-medium">Day</th>
              <th className="py-1 text-right font-medium">Tickets</th>
              <th className="py-1 text-right font-medium">Revenue</th>
            </tr>
          </thead>
          <tbody>
            {data.map((d) => (
              <tr key={d.date} className="border-t border-line">
                <td className="py-1">{shortDay(d.date)}</td>
                <td className="py-1 text-right">{count(d.tickets)}</td>
                <td className="py-1 text-right">{money(d.revenueCents)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </Panel>
  )
}

function DayTip({ active, payload }: { active?: boolean; payload?: readonly { payload?: DailySales }[] }) {
  const day = payload?.[0]?.payload
  if (!active || !day) return null
  return (
    <div className="rounded-lg bg-ink px-3 py-2 text-sm text-white">
      <p className="font-semibold">{shortDay(day.date)}</p>
      <p className="tabular-nums">
        {money(day.revenueCents)} from {count(day.tickets)} tickets
      </p>
    </div>
  )
}

export function FillMeter({ sold, capacity }: { sold: number; capacity: number }) {
  return (
    <div className="flex items-center gap-3">
      <div className="h-2 min-w-20 flex-1 overflow-hidden rounded-full bg-wash ring-1 ring-inset ring-line">
        <div className="h-full rounded-full bg-tier-2" style={{ width: percent(sold, capacity) }} />
      </div>
      <span className="w-28 text-right text-sm tabular-nums text-ink-2">
        {count(sold)} / {count(capacity)}
      </span>
    </div>
  )
}
