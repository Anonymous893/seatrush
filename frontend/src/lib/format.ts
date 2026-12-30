import type { Category } from './types'

const whole = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', maximumFractionDigits: 0 })
const exact = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })

export const money = (cents: number) => (cents % 100 === 0 ? whole : exact).format(cents / 100)
export const count = (n: number) => n.toLocaleString('en-US')
export const percent = (part: number, total: number) => (total === 0 ? '0%' : `${Math.round((part / total) * 100)}%`)

const format = (options: Intl.DateTimeFormatOptions) => {
  const formatter = new Intl.DateTimeFormat('en-US', options)
  return (iso: string) => formatter.format(new Date(iso))
}
export const dayAndTime = format({ weekday: 'short', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' })
export const fullDate = format({ weekday: 'long', month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' })
/** Plain dates such as 2026-05-01 must not shift with the viewer's time zone. */
export const shortDay = format({ month: 'short', day: 'numeric', timeZone: 'UTC' })

export const categoryName = (c: Category) => c.charAt(0) + c.slice(1).toLowerCase()

export function countdown(ms: number) {
  const seconds = Math.max(0, Math.ceil(ms / 1000))
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
}
