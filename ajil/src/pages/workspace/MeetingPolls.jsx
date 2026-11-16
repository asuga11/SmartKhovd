import { useEffect, useId, useState } from 'react'
import { api } from '../../services/apiClient.js'

function PollForm({ busy, onOpen }) {
  const [question, setQuestion] = useState('')
  const [options, setOptions] = useState(['Зөвшөөрнө', 'Татгалзана', 'Түдгэлзэнэ'])
  const [error, setError] = useState('')

  const submit = async event => {
    event.preventDefault()
    const labels = options.map(option => option.trim())
    if (!question.trim() || labels.some(label => !label) ||
        new Set(labels.map(label => label.toLowerCase())).size !== labels.length) {
      setError('Асуулт болон ялгаатай сонголтуудыг оруулна уу.')
      return
    }
    setError('')
    if (await onOpen({ question: question.trim(), options: labels })) setQuestion('')
  }

  return <form className="border-t border-divider pt-3" onSubmit={submit}>
    <fieldset disabled={busy} className="min-w-0 space-y-2">
      <label className="block space-y-1 text-sm font-medium">
        <span>Санал хураалтын асуулт</span>
        <input className="input" value={question} onChange={event => setQuestion(event.target.value)} maxLength={300} required />
      </label>
      {options.map((option, index) => <div key={index} className="flex items-end gap-2">
        <label className="min-w-0 flex-1 space-y-1 text-sm">
          <span>Сонголт {index + 1}</span>
          <input className="input" value={option} onChange={event =>
            setOptions(current => current.map((value, i) => i === index ? event.target.value : value))}
            maxLength={150} required />
        </label>
        {options.length > 2 && <button type="button" className="btn-ghost"
          aria-label={`Сонголт ${index + 1} хасах`}
          onClick={() => setOptions(current => current.filter((_, i) => i !== index))}>Хасах</button>}
      </div>)}
      {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
      <div className="flex flex-wrap gap-2">
        <button type="button" className="btn-ghost" disabled={options.length >= 10} onClick={() => setOptions(current => [...current, ''])}>Сонголт нэмэх</button>
        <button type="submit" className="btn">Санал хураалт нээх</button>
      </div>
    </fieldset>
  </form>
}

function PollCard({ poll, attended, canManage, busy, onVote, onClose }) {
  const [selection, setSelection] = useState('')
  const group = useId()
  const total = poll.options.reduce((sum, option) => sum + option.votes, 0)
  const canVote = attended && !poll.closed && poll.myOption == null

  return <form className="min-w-0 space-y-3 rounded-lg border border-divider p-4" onSubmit={event => {
    event.preventDefault()
    if (canVote && selection) onVote(Number(selection))
  }}>
    <fieldset disabled={busy} className="min-w-0 space-y-2">
      <legend className="break-words font-semibold text-ink">{poll.question}</legend>
      <p className="text-sm text-slate-600">{poll.closed ? 'Хаагдсан' : 'Санал авч байна'} · {total} санал</p>
      {poll.options.map(option => <div key={option.number} className="flex items-center justify-between gap-2 rounded-md bg-slate-50 px-3 py-2 text-sm">
        {canVote ? <label className="flex min-w-0 items-center gap-2">
          <input type="radio" name={group} value={option.number} checked={Number(selection) === option.number}
            onChange={event => setSelection(event.target.value)} required />
          <span className="min-w-0 break-words">{option.label}</span>
        </label> : <span className="min-w-0 break-words">
          {option.label}{poll.myOption === option.number && <strong className="ml-2 text-brand">Таны санал</strong>}
        </span>}
        <span className="shrink-0 text-slate-600">{option.votes} санал</span>
      </div>)}
      <div className="flex flex-wrap gap-2">
        {canVote && <button type="submit" disabled={!selection} className="btn">Санал өгөх</button>}
        {!poll.closed && canManage && <button type="button" className="btn-ghost"
          onClick={() => { if (window.confirm('Энэ санал хураалтыг хаах уу?')) onClose() }}>Санал хураалт хаах</button>}
      </div>
    </fieldset>
  </form>
}

export default function MeetingPolls({ workspaceId, meetingId, canManage = false }) {
  const [polls, setPolls] = useState(null)
  const [error, setError] = useState('')
  const [loadError, setLoadError] = useState('')
  const [busy, setBusy] = useState(false)
  const [reload, setReload] = useState(0)
  const [creating, setCreating] = useState(false)
  const [refreshingAfterAction, setRefreshingAfterAction] = useState(false)

  useEffect(() => {
    if (busy) return
    let active = true
    let timeout
    const load = async () => {
      try {
        const data = await api.meetingPolls(workspaceId, meetingId)
        if (active) {
          setPolls(data)
          setLoadError('')
          setRefreshingAfterAction(false)
        }
      } catch (e) {
        if (active) {
          setLoadError(e.message)
          setRefreshingAfterAction(false)
        }
      } finally {
        if (active) timeout = window.setTimeout(load, 5000)
      }
    }
    load()
    return () => { active = false; window.clearTimeout(timeout) }
  }, [workspaceId, meetingId, reload, busy])

  const run = async action => {
    if (busy || refreshingAfterAction) return false
    setBusy(true)
    setError('')
    try {
      await action()
      setRefreshingAfterAction(true)
      return true
    } catch (e) {
      setError(e.message)
      return false
    } finally {
      setBusy(false)
    }
  }

  return <section className="card space-y-3" aria-label="Санал хураалт">
    <div className="flex flex-wrap items-center justify-between gap-2">
      <h3 className="font-semibold text-ink">Санал хураалт</h3>
      <div className="flex flex-wrap gap-2">
        {canManage && polls && <button type="button" className="btn-ghost" disabled={busy}
          onClick={() => setCreating(value => !value)}>{creating ? 'Болих' : 'Санал хураалт нэмэх'}</button>}
        <button type="button" className="btn-ghost" disabled={busy} aria-label="Санал хураалтыг шинэчлэх"
          onClick={() => { setError(''); setReload(value => value + 1) }}>Шинэчлэх</button>
      </div>
    </div>
    {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
    {loadError && <p role="alert" className="text-sm text-red-700">{loadError}</p>}
    {!polls && !loadError && <p role="status" className="text-sm text-slate-600">Санал хураалт ачаалж байна…</p>}
    {creating && <PollForm busy={busy} onOpen={async body => {
      const opened = await run(() => api.openMeetingPoll(workspaceId, meetingId, body))
      if (opened) setCreating(false)
      return opened
    }} />}
    {polls && polls.items.length === 0 && <p className="text-sm text-slate-600">Одоогоор санал хураалт байхгүй.</p>}
    {polls && !polls.attended && polls.items.some(poll => !poll.closed) &&
      <p className="text-sm text-slate-600">Санал өгөхийн тулд хурлын QR кодоор ирцээ бүртгүүлнэ үү.</p>}
    {polls?.items.map(poll => <PollCard key={poll.id} poll={poll} attended={polls.attended} canManage={canManage} busy={busy || refreshingAfterAction}
      onVote={option => run(() => api.voteMeetingPoll(workspaceId, meetingId, poll.id, option))}
      onClose={() => run(() => api.closeMeetingPoll(workspaceId, meetingId, poll.id))} />)}
  </section>
}
