import { LoaderCircle } from 'lucide-react'
import type { ButtonHTMLAttributes, ReactNode } from 'react'
import { Link } from 'react-router'

const styles = {
  primary: 'bg-ink text-white hover:bg-black',
  secondary: 'bg-paper text-ink ring-1 ring-inset ring-line hover:ring-ink-3',
  danger: 'bg-paper text-flare-ink ring-1 ring-inset ring-line hover:ring-flare-ink',
}
const base =
  'inline-flex min-h-11 items-center justify-center gap-2 rounded-lg px-4 font-semibold transition-colors disabled:opacity-45'

export function Button({
  look = 'primary',
  busy = false,
  className = '',
  children,
  disabled,
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { look?: keyof typeof styles; busy?: boolean }) {
  return (
    <button type="button" className={`${base} ${styles[look]} ${className}`} disabled={disabled || busy} {...rest}>
      {busy && <LoaderCircle className="size-4 animate-spin" aria-hidden />}
      {children}
    </button>
  )
}

export function LinkButton({ to, look = 'primary', children }: { to: string; look?: keyof typeof styles; children: ReactNode }) {
  return (
    <Link to={to} className={`${base} ${styles[look]}`}>
      {children}
    </Link>
  )
}

export function Loading({ label }: { label: string }) {
  return (
    <div role="status" className="flex min-h-64 items-center justify-center gap-2 text-ink-2">
      <LoaderCircle className="size-5 animate-spin" aria-hidden /> {label}
    </div>
  )
}

export function Notice({
  title,
  children,
  action,
}: {
  title: string
  children?: ReactNode
  action?: { to: string; label: string } | { onClick: () => void; label: string }
}) {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center gap-4 px-6 py-20 text-center">
      <h1 className="wide text-2xl">{title}</h1>
      {children && <p className="text-ink-2">{children}</p>}
      {action &&
        ('to' in action ? (
          <LinkButton to={action.to}>{action.label}</LinkButton>
        ) : (
          <Button onClick={action.onClick}>{action.label}</Button>
        ))}
    </div>
  )
}

export function LoadFailed({ error, retry }: { error: Error; retry: () => void }) {
  return (
    <Notice title="That did not load" action={{ onClick: retry, label: 'Try again' }}>
      {error.message}
    </Notice>
  )
}

export function FormError({ children }: { children: ReactNode }) {
  return (
    <p role="alert" className="rounded-lg bg-flare-wash px-3 py-2 text-sm font-medium text-flare-ink">
      {children}
    </p>
  )
}

export const Panel = ({ className = '', children }: { className?: string; children: ReactNode }) => (
  <section className={`rounded-xl bg-paper p-5 ring-1 ring-line ${className}`}>{children}</section>
)
