import { useEffect, useState } from 'react'
import { Icon } from '../ui/index.jsx'
import { notificationService } from '../../services/notificationService.js'

export default function NotificationBell({ onOpen }) {
  const [state, setState] = useState({ count: 0, error: false })
  useEffect(() => {
    let active = true
    let pending = false
    const refresh = async () => {
      if (pending || document.hidden) return
      pending = true
      try {
        if (!active) return
        const data = await notificationService.list({ limit: 1, unreadOnly: true })
        if (active) setState({ count: data.unreadCount, error: false })
      } catch { if (active) setState(previous => ({ ...previous, error: true })) }
      finally { pending = false }
    }
    refresh()
    const timer = setInterval(refresh, 30000)
    window.addEventListener('notifications-changed', refresh)
    window.addEventListener('focus', refresh)
    return () => {
      active = false
      clearInterval(timer)
      window.removeEventListener('notifications-changed', refresh)
      window.removeEventListener('focus', refresh)
    }
  }, [])
  return <button type="button" className="relative inline-flex min-h-10 min-w-10 items-center justify-center rounded-xl border border-divider bg-white p-2 text-slate-600 hover:bg-slate-50" onClick={onOpen}
    aria-label={state.error ? 'Мэдэгдэл — ачаалж чадсангүй' : `Мэдэгдэл, ${state.count} уншаагүй`}>
    <Icon n="bell" />
    {(state.count > 0 || state.error) && <span aria-hidden="true" className="absolute -right-1 -top-1 rounded-full bg-brand px-1.5 text-xs font-semibold text-white">{state.error ? '!' : state.count > 99 ? '99+' : state.count}</span>}
  </button>
}
