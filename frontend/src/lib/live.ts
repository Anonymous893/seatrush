import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useEffectEvent, useState } from 'react'
import { DEMO } from './demo'
import type { Seat, SeatsChanged } from './types'

type Unsubscribe = () => void

async function subscribe(
  eventId: string,
  onChange: (change: SeatsChanged) => void,
  onStatus: (connected: boolean) => void,
): Promise<Unsubscribe> {
  if (DEMO) {
    const { watchCrowd } = await import('../demo/crowd')
    onStatus(true)
    return watchCrowd(eventId, onChange)
  }
  const { Client } = await import('@stomp/stompjs')
  const client = new Client({
    brokerURL: `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`,
    reconnectDelay: 2000,
    onConnect: () => {
      client.subscribe(`/topic/events/${eventId}/seats`, (m) => onChange(JSON.parse(m.body) as SeatsChanged))
      onStatus(true)
    },
    onWebSocketClose: () => onStatus(false),
  })
  client.activate()
  return () => void client.deactivate()
}

/** Keeps the cached seat map in step with the server. Returns whether the live connection is up. */
export function useLiveSeats(eventId: string, onChange: (change: SeatsChanged) => void) {
  const queries = useQueryClient()
  const [connected, setConnected] = useState(false)
  const handle = useEffectEvent((change: SeatsChanged) => {
    const changed = new Set(change.seatIds)
    queries.setQueryData<Seat[]>(['seats', eventId], (seats) =>
      seats?.map((s) => (changed.has(s.id) && s.status !== change.status ? { ...s, status: change.status } : s)),
    )
    onChange(change)
  })

  useEffect(() => {
    let stop: Unsubscribe | undefined
    let closed = false
    void subscribe(eventId, (c) => handle(c), (up) => {
      if (closed) return
      setConnected(up)
      // Catch up on whatever changed while the socket was down.
      if (up) void queries.invalidateQueries({ queryKey: ['seats', eventId] })
    }).then((unsubscribe) => {
      if (closed) unsubscribe()
      else stop = unsubscribe
    })
    return () => {
      closed = true
      stop?.()
    }
  }, [eventId, queries])

  return connected
}
