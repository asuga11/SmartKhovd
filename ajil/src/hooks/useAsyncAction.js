import { useCallback, useEffect, useRef, useState } from 'react'

export default function useAsyncAction() {
  const locked = useRef(false)
  const mounted = useRef(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEffect(() => { mounted.current = true; return () => { mounted.current = false } }, [])
  const run = useCallback(async action => {
    if (locked.current) return null
    locked.current = true
    setBusy(true)
    setError('')
    try { return await action() }
    catch (err) {
      if (mounted.current) setError(err?.message || 'Үйлдэл амжилтгүй боллоо. Дахин оролдоно уу.')
      return false
    } finally {
      locked.current = false
      if (mounted.current) setBusy(false)
    }
  }, [])
  return { busy, error, run }
}
