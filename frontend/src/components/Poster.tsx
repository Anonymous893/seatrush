import type { ReactNode } from 'react'
import type { Category } from '../lib/types'

/** Flat two-ink posters drawn from the event id, so every event has artwork without shipping any images. */
const INKS = [
  ['#ff5a1f', '#ffd9c7'],
  ['#1b2a9c', '#aebcff'],
  ['#0b5d4b', '#b9ecd2'],
  ['#f2b705', '#3b2c00'],
  ['#c2185b', '#ffc9dc'],
  ['#12141c', '#ff8a5e'],
  ['#0f7fa8', '#c8f1ff'],
] as const

function hash(text: string) {
  let h = 2166136261
  for (const c of text) h = Math.imul(h ^ c.charCodeAt(0), 16777619)
  return h >>> 0
}

const range = (n: number) => Array.from({ length: n }, (_, i) => i)

function art(category: Category, seed: number, ink: string): ReactNode {
  const k = seed % 5
  switch (category) {
    case 'MUSIC':
      return range(9).map((i) => (
        <circle key={i} cx={60 + k * 45} cy={150} r={14 + i * 22} fill="none" stroke={ink} strokeWidth={9} />
      ))
    case 'SPORTS':
      return range(10).map((i) => (
        <path key={i} d={`M${i * 48 - 90 + k * 6} 210 l110 -220 h${10 + i * 2} l-110 220z`} fill={ink} />
      ))
    case 'THEATER':
      return range(8).map((i) => (
        <path key={i} d={`M${i * 42 - 4} 0 h36 v${70 + Math.abs(i - 3.5) * (22 + k * 3)} a18 18 0 0 1 -36 0z`} fill={ink} />
      ))
    case 'COMEDY':
      return (
        <>
          <circle cx={90 + k * 10} cy={86} r={64} fill={ink} />
          <circle cx={230 + k * 6} cy={104} r={64} fill="none" stroke={ink} strokeWidth={12} />
          <path d={`M${50 + k * 10} 96 a40 40 0 0 0 80 0z`} fill="currentColor" />
        </>
      )
    case 'TECH':
      return range(66).map((i) => {
        const size = 4 + ((seed >> i % 24) & 7) * 1.9
        return (
          <rect key={i} x={14 + (i % 11) * 28 - size / 2} y={20 + Math.floor(i / 11) * 28 - size / 2} width={size} height={size} fill={ink} />
        )
      })
    case 'COMMUNITY':
      return range(3).map((row) => (
        <g key={row} transform={`translate(${-20 - row * 14 - k * 3} ${10 + row * 56})`}>
          <path d="M0 0 h400" stroke={ink} strokeWidth={3} />
          {range(10).map((i) => (
            <path key={i} d={`M${i * 40} 0 h32 l-16 34z`} fill={ink} opacity={(i + row) % 3 === 0 ? 0.45 : 1} />
          ))}
        </g>
      ))
  }
}

export function Poster({
  id,
  category,
  imageUrl,
  className = '',
}: {
  id: string
  category: Category
  imageUrl: string | null
  className?: string
}) {
  if (imageUrl) return <img src={imageUrl} alt="" className={`object-cover ${className}`} />
  const seed = hash(id)
  const [paper, ink] = INKS[seed % INKS.length]!
  return (
    <svg viewBox="0 0 310 180" preserveAspectRatio="xMidYMid slice" className={className} style={{ background: paper, color: paper }} aria-hidden>
      {art(category, seed >>> 3, ink)}
    </svg>
  )
}
