import { lazy, Suspense } from 'react'
import { Route, Routes } from 'react-router'
import { Layout, RequireSignIn } from './components/Layout'
import { Loading, Notice } from './components/ui'
import { BookingPage } from './pages/BookingPage'
import { BrowsePage } from './pages/BrowsePage'
import { EventPage } from './pages/EventPage'
import { MyTicketsPage } from './pages/MyTicketsPage'

// Buyers never download the organizer tools or the chart library.
const Dashboard = lazy(() => import('./pages/organizer/DashboardPage'))
const Report = lazy(() => import('./pages/organizer/ReportPage'))
const NewEvent = lazy(() => import('./pages/organizer/NewEventPage'))
const CheckIn = lazy(() => import('./pages/organizer/CheckInPage'))

export function App() {
  return (
    <Suspense fallback={<Loading label="Loading" />}>
      <Routes>
        <Route element={<Layout />}>
          <Route index element={<BrowsePage />} />
          <Route path="events/:id" element={<EventPage />} />
          <Route element={<RequireSignIn />}>
            <Route path="bookings" element={<MyTicketsPage />} />
            <Route path="bookings/:id" element={<BookingPage />} />
          </Route>
          <Route path="organizer" element={<RequireSignIn organizer />}>
            <Route index element={<Dashboard />} />
            <Route path="events/new" element={<NewEvent />} />
            <Route path="events/:id" element={<Report />} />
            <Route path="check-in" element={<CheckIn />} />
          </Route>
          <Route path="*" element={<Notice title="There is no page here" action={{ to: '/', label: 'Browse events' }} />} />
        </Route>
      </Routes>
    </Suspense>
  )
}
