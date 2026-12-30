import { NavLink, Link, Outlet } from 'react-router'
import { useAuth } from '../lib/auth'
import { DEMO } from '../lib/demo'
import { Button, Notice } from './ui'

const tab = ({ isActive }: { isActive: boolean }) =>
  `flex min-h-11 items-center whitespace-nowrap border-b-2 px-1 font-semibold ${
    isActive ? 'border-ink' : 'border-transparent text-ink-2 hover:text-ink'
  }`

export function Layout() {
  const { name, isOrganizer, signIn, signOut } = useAuth()
  return (
    <div className="flex min-h-dvh flex-col">
      {DEMO && (
        <p className="bg-ink px-4 py-2 text-center text-sm text-white">
          Demo: the server, the other buyers and the payments are all simulated in your browser.
        </p>
      )}
      <header className="border-b border-line bg-paper">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center gap-x-6 px-4 sm:px-6">
          <Link to="/" className="wide flex min-h-14 items-center gap-2 text-xl">
            <img src={`${import.meta.env.BASE_URL}favicon.svg`} alt="" className="size-7" /> SeatRush
          </Link>
          <nav aria-label="Main" className="order-last flex w-full gap-5 sm:order-none sm:w-auto">
            <NavLink to="/" end className={tab}>
              Events
            </NavLink>
            {name && (
              <NavLink to="/bookings" className={tab}>
                My tickets
              </NavLink>
            )}
            {isOrganizer && (
              <NavLink to="/organizer" className={tab}>
                Organizer
              </NavLink>
            )}
          </nav>
          <div className="ml-auto flex items-center gap-3 text-sm">
            {name ? (
              <>
                <span className="text-ink-2">{name}</span>
                {!DEMO && (
                  <Button look="secondary" onClick={signOut}>
                    Sign out
                  </Button>
                )}
              </>
            ) : (
              <Button onClick={signIn}>Sign in</Button>
            )}
          </div>
        </div>
      </header>
      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 sm:py-8">
        <Outlet />
      </main>
    </div>
  )
}

export function RequireSignIn({ organizer = false }: { organizer?: boolean }) {
  const { name, isOrganizer, signIn } = useAuth()
  if (!name) {
    return (
      <Notice title="Sign in to continue" action={{ onClick: signIn, label: 'Sign in' }}>
        Your tickets and events are tied to your account.
      </Notice>
    )
  }
  if (organizer && !isOrganizer) {
    return (
      <Notice title="This area is for organizers" action={{ to: '/', label: 'Browse events' }}>
        Your account can buy tickets, but it cannot sell them.
      </Notice>
    )
  }
  return <Outlet />
}
