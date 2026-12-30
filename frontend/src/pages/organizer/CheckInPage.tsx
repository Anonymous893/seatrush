import { useMutation } from '@tanstack/react-query'
import { Check, X } from 'lucide-react'
import { useState } from 'react'
import { Button, Panel } from '../../components/ui'
import { api } from '../../lib/api'
import { seatLabel } from '../../lib/seating'

/** Hardware QR scanners type the code and press Enter, so a focused text field is all they need. */
export default function CheckInPage() {
  const [code, setCode] = useState('')
  const checkIn = useMutation({ mutationFn: api.checkIn, onSettled: () => setCode('') })
  return (
    <div className="mx-auto max-w-xl">
      <h1 className="wide text-3xl">Check in guests</h1>
      <p className="mt-2 text-ink-2">Scan a ticket with a USB or Bluetooth scanner, or paste its code.</p>
      <form
        className="mt-6 flex gap-3"
        onSubmit={(e) => {
          e.preventDefault()
          if (code.trim()) checkIn.mutate(code.trim())
        }}
      >
        <input
          autoFocus
          aria-label="Ticket code"
          value={code}
          onChange={(e) => setCode(e.target.value)}
          className="min-h-12 min-w-0 flex-1 rounded-lg bg-paper px-4 font-mono ring-1 ring-inset ring-line"
        />
        <Button type="submit" busy={checkIn.isPending}>
          Check in
        </Button>
      </form>
      <div aria-live="assertive" className="mt-6">
        {checkIn.isSuccess && (
          <Panel className="flex items-start gap-4">
            <Check className="size-8 shrink-0 text-good" aria-hidden />
            <div>
              <p className="wide text-xl">Welcome, {checkIn.data.attendee}</p>
              <p className="text-ink-2">{checkIn.data.eventTitle}</p>
              <p className="mt-2 font-semibold">
                {checkIn.data.section}, {seatLabel(checkIn.data)}
              </p>
            </div>
          </Panel>
        )}
        {checkIn.isError && (
          <Panel className="flex items-start gap-4">
            <X className="size-8 shrink-0 text-flare-ink" aria-hidden />
            <div>
              <p className="wide text-xl">Do not admit</p>
              <p className="text-ink-2">{checkIn.error.message}</p>
            </div>
          </Panel>
        )}
      </div>
    </div>
  )
}
