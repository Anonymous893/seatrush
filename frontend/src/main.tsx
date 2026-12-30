import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import { App } from './App'
import './index.css'
import { ApiError } from './lib/api'
import { AuthProvider, restoreSession } from './lib/auth'

const queries = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 15_000,
      // Retry when the network or server hiccups. A 4xx will not change by asking again.
      retry: (attempts, error) => attempts < 2 && !(error instanceof ApiError && error.status >= 400 && error.status < 500),
    },
  },
})

if (import.meta.env.VITE_DEMO === 'true') {
  const { startDemo } = await import('./demo/browser')
  await startDemo()
}
const user = await restoreSession()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queries}>
      <AuthProvider initial={user}>
        <BrowserRouter basename={import.meta.env.BASE_URL}>
          <App />
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  </StrictMode>,
)
