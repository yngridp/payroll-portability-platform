import { useCallback, useEffect, useRef, useState } from 'react'
import { getOperation, type Operation } from '../api/operations'

const POLL_INTERVAL_MS = 2000 // the Central suggests checking again after 2 seconds (Retry-After)
const ACTIVE_STATUSES: Operation['status'][] = ['REQUESTED', 'PENDING']

/**
 * Keeps an operation up to date while the Central has not decided yet (REQUESTED / PENDING):
 * checks every 2 seconds and stops by itself once the operation reaches any other status.
 * `refresh` does the same check on demand (manual "Refresh status" button).
 */
export function useOperationPolling(operation: Operation, onUpdate: (operation: Operation) => void) {
  const [refreshing, setRefreshing] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const onUpdateRef = useRef(onUpdate)
  const inFlightRef = useRef(false)

  useEffect(() => {
    onUpdateRef.current = onUpdate
  })

  const { id } = operation
  const polling = ACTIVE_STATUSES.includes(operation.status)

  const refresh = useCallback(async () => {
    if (inFlightRef.current) return // never stack requests when the backend is slow
    inFlightRef.current = true
    setRefreshing(true)
    try {
      const updated = await getOperation(id)
      setError(null)
      onUpdateRef.current(updated)
    } catch (err) {
      setError(err)
    } finally {
      inFlightRef.current = false
      setRefreshing(false)
    }
  }, [id])

  useEffect(() => {
    if (!polling) return
    const timer = setInterval(() => void refresh(), POLL_INTERVAL_MS)
    return () => clearInterval(timer)
  }, [polling, refresh])

  return { polling, refreshing, error, refresh }
}
