import { useEffect, useRef, useState } from 'react'
import { notificationService, notificationsChanged } from '../../services/notificationService.js'
import useAsyncAction from '../../hooks/useAsyncAction.js'

export default function NotificationsPage({ onOpenJob, go }) {
  const [inbox, setInbox] = useState({ items: [], nextCursor: null, unreadCount: 0 })
  const [preferences, setPreferences] = useState(null)
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [reload, setReload] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const generation = useRef(0)
  const action = useAsyncAction()
  useEffect(() => {
    const epoch = ++generation.current
    setLoading(true); setError(''); setInbox({ items: [], nextCursor: null, unreadCount: 0 })
    Promise.all([notificationService.list({ unreadOnly }), notificationService.preferences()])
      .then(([data, preference]) => { if (epoch === generation.current) { setInbox(data); setPreferences(preference) } })
      .catch(err => { if (epoch === generation.current) setError(err.message) })
      .finally(() => { if (epoch === generation.current) setLoading(false) })
    return () => { generation.current++ }
  }, [unreadOnly, reload])

  const read = item => action.run(async () => {
    const epoch = generation.current
    if (!item.readAt) await notificationService.read(item.id)
    if (epoch !== generation.current) return
    if (!item.readAt) setInbox(previous => ({ ...previous, unreadCount: Math.max(0, previous.unreadCount - 1),
      items: unreadOnly ? previous.items.filter(row => row.id !== item.id) : previous.items.map(row => row.id === item.id ? { ...row, readAt: new Date().toISOString() } : row) }))
    notificationsChanged()
    if (item.resourceType === 'JOB') await onOpenJob(item.resourceId)
    else if (item.resourceType === 'MEETING') go('meetings')
    else if (item.resourceType === 'REQUEST') go('req')
  })
  const more = () => action.run(async () => {
    const epoch = generation.current
    const data = await notificationService.list({ unreadOnly, before: inbox.nextCursor })
    if (epoch === generation.current) setInbox(previous => ({ ...data, items: [...previous.items, ...data.items] }))
  })
  const allRead = () => action.run(async () => {
    const epoch = generation.current
    await notificationService.readAll()
    if (epoch === generation.current) { notificationsChanged(); setReload(value => value + 1) }
  })
  const toggleReminders = enabled => action.run(async () => {
    const epoch = generation.current
    const data = await notificationService.savePreferences(enabled)
    if (epoch === generation.current) setPreferences(data)
  })

  return <div className="space-y-4">
    <section className="card flex flex-wrap items-center justify-between gap-4">
      <div><p className="font-semibold text-ink">{inbox.unreadCount} уншаагүй</p><p className="mt-1 text-sm text-slate-500">Ажил, хүсэлт, хурал болон хугацааны сануулга.</p></div>
      <button className="btn-ghost" type="button" disabled={action.busy || loading || !inbox.unreadCount} onClick={allRead}>Бүгдийг уншсан болгох</button>
      {preferences && <label className="flex w-full items-center gap-2 text-sm"><input type="checkbox" checked={preferences.remindersEnabled} disabled={action.busy || loading} onChange={event => toggleReminders(event.target.checked)} />Хугацаа дөхсөн болон хэтэрсэн ажлын сануулга авах</label>}
    </section>
    <div className="flex flex-wrap items-center gap-3"><label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={unreadOnly} disabled={action.busy} onChange={event => setUnreadOnly(event.target.checked)} />Зөвхөн уншаагүй</label><button type="button" className="btn-ghost" disabled={loading || action.busy} onClick={() => setReload(value => value + 1)}>Дахин ачаалах</button></div>
    {(error || action.error) && <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">{error || action.error}</p>}
    {loading ? <p role="status" className="card text-sm text-slate-500">Мэдэгдэл ачаалж байна…</p> : !error && (inbox.items.length ? <ul className="space-y-2">{inbox.items.map(item => <li key={item.id}>
      <button type="button" disabled={action.busy} onClick={() => read(item)} className={`card w-full text-left transition-colors hover:bg-slate-50 ${!item.readAt ? 'border-l-4 border-l-brand' : ''}`}>
        <div className="flex flex-wrap items-center justify-between gap-2"><strong className="text-sm text-ink">{!item.readAt && <span className="mr-2 text-brand">●<span className="sr-only">Уншаагүй</span></span>}{item.title}</strong><time className="text-xs text-slate-500">{new Date(item.createdAt).toLocaleString('mn-MN')}</time></div><p className="mt-2 break-words text-sm text-slate-600">{item.message}</p>
      </button>
    </li>)}</ul> : <p className="card text-center text-sm text-slate-500">{unreadOnly ? 'Уншаагүй мэдэгдэл алга.' : 'Мэдэгдэл ирээгүй байна.'}</p>)}
    {!loading && inbox.nextCursor && <button type="button" className="btn-ghost" disabled={action.busy} onClick={more}>Өмнөх мэдэгдлүүд</button>}
  </div>
}
