import { useEffect, useId, useRef, useState } from 'react'
import { api } from '../../services/apiClient.js'

function MinutesList({ entries, people }) {
  const [speaker, setSpeaker] = useState('')
  const names = new Map(people.map(person => [String(person.userId), person.name]))
  const nameFor = id => names.get(String(id)) || `Хэрэглэгч #${id}`
  const contributors = entry => [entry.speakerId, ...(entry.replies ?? []).map(reply => reply.responderId)]
    .filter(id => id != null).map(String)
  const speakers = [...new Set(entries.flatMap(contributors))]
  const currentSpeaker = speakers.includes(speaker) ? speaker : ''
  const topics = new Map()
  entries.forEach((entry, index) => {
    if (currentSpeaker && !contributors(entry).includes(currentSpeaker)) return
    if (!topics.has(entry.topic)) topics.set(entry.topic, [])
    topics.get(entry.topic).push({ ...entry, index })
  })

  if (!entries.length) return <p className="text-sm text-slate-500">Одоогоор тэмдэглэл оруулаагүй байна.</p>
  return <div className="space-y-3">
    {speakers.length > 0 && <label className="block max-w-xs space-y-1 text-sm font-medium">
      <span>Ярьсан эсвэл хариулсан хүнээр шүүх</span>
      <select className="input" value={currentSpeaker} onChange={event => setSpeaker(event.target.value)}>
        <option value="">Бүгд</option>
        {speakers.map(id => <option key={id} value={id}>{nameFor(id)}</option>)}
      </select>
    </label>}
    {[...topics].map(([topic, notes]) => <section key={topic} className="rounded-lg border border-divider px-4 py-3">
      <h4 className="break-words font-semibold text-ink">{topic}</h4>
      <ul className="mt-2 divide-y divide-divider">
        {notes.map(note => <li key={note.index} className="space-y-1 py-2 text-sm">
          <p className="break-words font-medium text-ink">{note.speakerId == null ? 'Ерөнхий тэмдэглэл' : `Асуудал хөндсөн хүн · ${nameFor(note.speakerId)}`}</p>
          <p className="whitespace-pre-wrap break-words text-slate-700">{note.discussion}</p>
          {!!note.replies?.length && <div className="mt-2 border-l-2 border-divider pl-3">
            <p className="font-medium">Хариултууд</p>
            <ul className="divide-y divide-divider">
              {note.replies.map((reply, index) => <li key={index} className="space-y-1 py-2">
                <p className="break-words font-medium">{nameFor(reply.responderId)}</p>
                <p className="whitespace-pre-wrap break-words text-slate-700">{reply.text}</p>
              </li>)}
            </ul>
          </div>}
          {note.decision && <div className="mt-2 rounded-lg bg-slate-50 p-3">
            <p className="font-medium">Шийдвэр</p>
            <p className="whitespace-pre-wrap break-words text-slate-700">{note.decision}</p>
          </div>}
        </li>)}
      </ul>
    </section>)}
  </div>
}

function PersonOptions({ people }) {
  return people.map(person => <option key={person.userId} value={person.userId}>
    {person.name}{person.attended ? ' · Ирц бүртгүүлсэн' : ''}
  </option>)
}

function MinutesEditor({ draft, people, busy, conflict, maxReplies, onChange, onAdd, onRemove, newReply, onSave, onCancel }) {
  const topicSuggestions = useId()
  const topics = [...new Set(draft.map(entry => entry.topic.trim()).filter(Boolean))]

  return <form className="space-y-4" onSubmit={onSave}>
    <datalist id={topicSuggestions}>{topics.map(topic => <option key={topic} value={topic} />)}</datalist>
    {draft.map((entry, index) => <fieldset key={entry.key} disabled={busy} className="grid min-w-0 gap-3 rounded-lg border border-divider p-4 sm:grid-cols-2">
      <legend className="px-1 text-sm font-semibold">Тэмдэглэл {index + 1}</legend>
      <label className="space-y-1 text-sm font-medium">
        <span>Хэлэлцсэн асуудал</span>
        <input className="input" list={topicSuggestions} required maxLength={150} value={entry.topic}
          onChange={event => onChange(entry.key, 'topic', event.target.value)} />
      </label>
      <fieldset className="min-w-0 space-y-2 rounded-lg border border-divider p-3 sm:col-span-2">
        <legend className="px-1 text-sm font-semibold">Хэлсэн санал, ярилцсан зүйл</legend>
        <label className="block space-y-1 text-sm font-medium sm:max-w-sm">
          <span>Ярьсан хүн</span>
          <select className="input" value={entry.speakerId} onChange={event => onChange(entry.key, 'speakerId', event.target.value)}>
            <option value="">Ерөнхий тэмдэглэл</option>
            <PersonOptions people={people} />
          </select>
        </label>
        <label className="block space-y-1 text-sm font-medium">
          <span>Юу гэж хэлсэн</span>
          <textarea className="input" required maxLength={4000} value={entry.discussion}
            onChange={event => onChange(entry.key, 'discussion', event.target.value)} />
        </label>
      </fieldset>
      <div className="min-w-0 space-y-3 border-t border-divider pt-3 sm:col-span-2">
        <h4 className="text-sm font-semibold">Хариултууд</h4>
        {entry.replies.map((reply, index) => {
          const updateReply = (field, value) => onChange(entry.key, 'replies', entry.replies.map(item =>
            item.key === reply.key ? { ...item, [field]: value } : item))
          return <fieldset key={reply.key} className="min-w-0 space-y-2 rounded-lg border border-divider p-3">
            <legend className="px-1 text-sm font-medium">Хариулт {index + 1}</legend>
            <label className="block space-y-1 text-sm">
              <span>Хариулсан хүн</span>
              <select className="input" required value={reply.responderId} onChange={event => updateReply('responderId', event.target.value)}>
                <option value="">Хүн сонгох</option>
                <PersonOptions people={people} />
              </select>
            </label>
            <label className="block space-y-1 text-sm">
              <span>Юу гэж хариулсан</span>
              <textarea className="input" required maxLength={4000} value={reply.text} onChange={event => updateReply('text', event.target.value)} />
            </label>
            <button type="button" className="btn-ghost text-red-700" onClick={() =>
              onChange(entry.key, 'replies', entry.replies.filter(item => item.key !== reply.key))}>Хариулт хасах</button>
          </fieldset>
        })}
        {maxReplies > 0 ? <button type="button" className="btn-ghost" disabled={entry.replies.length >= maxReplies}
          onClick={() => onChange(entry.key, 'replies', [...entry.replies, newReply()])}>Хариулт нэмэх</button>
          : <p className="text-sm text-slate-600">Хариулт нэмэхэд серверийн шинэ хувилбар шаардлагатай.</p>}
      </div>
      <label className="space-y-1 text-sm font-medium sm:col-span-2">
        <span>Гарсан шийдвэр</span>
        <textarea className="input" maxLength={2000} value={entry.decision}
          onChange={event => onChange(entry.key, 'decision', event.target.value)} />
      </label>
      <button type="button" className="btn-ghost justify-self-start text-red-700" onClick={() => onRemove(entry.key)}>
        Тэмдэглэл {index + 1} хасах
      </button>
    </fieldset>)}
    <div className="flex flex-wrap gap-2">
      <button type="button" className="btn-ghost" onClick={onAdd} disabled={busy || draft.length >= 100}>Хэлсэн санал нэмэх</button>
      <button type="submit" className="btn" disabled={busy || conflict}>{busy ? 'Хадгалж байна…' : 'Хадгалах'}</button>
      <button type="button" className="btn-ghost" onClick={onCancel} disabled={busy}>Болих</button>
    </div>
  </form>
}

export default function MeetingMinutes({ workspaceId, meetingId, canManage, onRecorderChange, onEditingChange }) {
  const [minutes, setMinutes] = useState(null)
  const [draft, setDraft] = useState(null)
  const [recorderId, setRecorderId] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [reload, setReload] = useState(0)
  const [conflict, setConflict] = useState(false)
  const [latest, setLatest] = useState(null)
  const nextKey = useRef(0)
  const editing = draft !== null

  useEffect(() => {
    if (!editing) return
    const warn = event => { event.preventDefault(); event.returnValue = true }
    onEditingChange(true)
    window.addEventListener('beforeunload', warn)
    return () => {
      onEditingChange(false)
      window.removeEventListener('beforeunload', warn)
    }
  }, [editing, onEditingChange])

  useEffect(() => {
    let active = true
    api.meetingMinutes(workspaceId, meetingId).then(data => {
      if (!active) return
      setMinutes(data)
      setRecorderId(String(data.recorderId ?? ''))
    }).catch(e => { if (active) setError(e.message) })
    return () => { active = false }
  }, [workspaceId, meetingId, reload])

  const refresh = () => {
    setMinutes(null)
    setError('')
    setMessage('')
    setReload(value => value + 1)
  }

  const assign = async event => {
    event.preventDefault()
    if (busy || !recorderId || recorderId === String(minutes.recorderId)) return
    setBusy(true)
    setError('')
    setMessage('')
    try {
      const updated = await api.assignMeetingRecorder(workspaceId, meetingId, Number(recorderId), minutes.revision)
      setMinutes(updated)
      onRecorderChange(updated.recorderId)
      setMessage('Тэмдэглэл хөтлөгч томилогдлоо.')
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  const newEntry = (topic = '') => ({ key: nextKey.current++, topic, speakerId: '', discussion: '', decision: '', replies: [] })
  const newReply = (reply = {}) => ({ key: nextKey.current++, responderId: String(reply.responderId ?? ''), text: reply.text ?? '' })
  const startEdit = () => {
    setError('')
    setMessage('')
    setLatest(null)
    setConflict(false)
    setDraft(minutes.entries.length ? minutes.entries.map(entry => ({
      ...entry, key: nextKey.current++, speakerId: String(entry.speakerId ?? ''),
      replies: (entry.replies ?? []).map(newReply),
    })) : [newEntry()])
  }

  const save = async event => {
    event.preventDefault()
    if (busy || conflict) return
    const entries = draft.map(({ topic, speakerId, discussion, decision, replies }) => ({
      topic: topic.trim(), speakerId: speakerId ? Number(speakerId) : null, discussion: discussion.trim(), decision: (decision ?? '').trim(),
      replies: replies.map(reply => ({ responderId: Number(reply.responderId), text: reply.text.trim() })),
    }))
    if (entries.some(entry => !entry.topic || !entry.discussion)) {
      setError('Мөр бүрд хэлэлцсэн асуудал болон ярилцсан зүйлээ оруулна уу.')
      return
    }
    if (entries.some(entry => entry.replies.some(reply => !reply.responderId || !reply.text))) {
      setError('Хариулт бүрд хариулсан хүнийг сонгож, хэлсэн хариултыг бичнэ үү.')
      return
    }
    const clearEntries = entries.length === 0 && minutes.entries.length > 0
    if (clearEntries && !window.confirm('Энэ хурлын бүх тэмдэглэл, хариултыг устгах уу?')) return
    setBusy(true)
    setError('')
    try {
      setMinutes(await api.saveMeetingMinutes(workspaceId, meetingId, {
        revision: minutes.revision, entries, ...(clearEntries ? { clearEntries: true } : {}),
      }))
      setDraft(null)
      setMessage('Хурлын тэмдэглэл хадгалагдлаа.')
    } catch (e) {
      if (e.status === 409) setConflict(true)
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  const loadLatest = async () => {
    setBusy(true)
    try {
      setLatest(await api.meetingMinutes(workspaceId, meetingId))
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  const cancelEdit = () => {
    setDraft(null)
    setError('')
    if (latest) {
      setMinutes(latest)
      setRecorderId(String(latest.recorderId ?? ''))
      onRecorderChange(latest.recorderId)
    } else if (conflict) {
      refresh()
    }
  }

  const eligibleRecorders = minutes?.people.filter(person => person.activeMember) ?? []
  return <section className="card space-y-4" aria-label="Хурлын тэмдэглэл">
    <div className="flex flex-wrap items-center justify-between gap-2">
      <h3 className="font-semibold text-ink">Хурлын тэмдэглэл</h3>
      {!editing && (minutes || error) && <button type="button" className="btn-ghost" aria-label="Хурлын тэмдэглэл шинэчлэх" onClick={refresh} disabled={busy}>Шинэчлэх</button>}
    </div>
    {!minutes && !error && <p role="status" className="text-sm text-slate-500">Тэмдэглэл ачаалж байна…</p>}
    {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
    {message && <p role="status" className="text-sm font-medium text-emerald-700">{message}</p>}
    {minutes && <>
      {minutes.recorderName && <p className="text-sm text-slate-700">Тэмдэглэл хөтлөгч <strong>{minutes.recorderName}</strong></p>}
      {canManage && !draft && <form className="flex flex-wrap items-end gap-2" onSubmit={assign}>
        <label className="min-w-0 max-w-full space-y-1 text-sm font-medium">
          <span>{minutes.recorderId ? 'Хөтлөгч солих' : 'Тэмдэглэл хөтлөгч сонгох'}</span>
          <select className="input" required value={recorderId} disabled={busy} onChange={event => setRecorderId(event.target.value)}>
            <option value="">Гишүүн сонгох</option>
            {minutes.recorderId && !eligibleRecorders.some(person => person.userId === minutes.recorderId) &&
              <option value={minutes.recorderId} disabled>{minutes.recorderName}</option>}
            {eligibleRecorders.map(person => <option key={person.userId} value={person.userId}>{person.name}</option>)}
          </select>
        </label>
        <button type="submit" className="btn-ghost" disabled={busy || !recorderId || recorderId === String(minutes.recorderId)}>Томилох</button>
      </form>}
      {editing && conflict && <div className="space-y-3 rounded-lg border border-divider p-4">
        <p className="text-sm text-slate-700">Таны ноорог доор хадгалагдсан хэвээр байна. Засварыг үргэлжлүүлэхийн тулд сүүлийн хувилбарыг шалгаж, хэрэгтэй бичвэрээ хуулж аваад шинэ хувилбараас засвараа эхлүүлнэ үү.</p>
        {!latest && <button className="btn-ghost" type="button" onClick={loadLatest} disabled={busy}>Сүүлийн хувилбарыг харах</button>}
        {latest && <>
          <h4 className="font-semibold text-ink">Сүүлд хадгалсан тэмдэглэл</h4>
          <MinutesList entries={latest.entries} people={latest.people} />
        </>}
      </div>}
      {editing ? <MinutesEditor
        draft={draft} people={minutes.people} busy={busy} conflict={conflict} maxReplies={minutes.maxRepliesPerEntry ?? 0} newReply={newReply}
        onChange={(key, field, value) => setDraft(current => current.map(entry => entry.key === key ? { ...entry, [field]: value } : entry))}
        onAdd={() => {
          const entry = newEntry(draft.at(-1)?.topic)
          setDraft(current => [...current, entry])
        }}
        onRemove={key => setDraft(current => current.filter(entry => entry.key !== key))}
        onSave={save} onCancel={cancelEdit}
      /> : <>
        <MinutesList entries={minutes.entries} people={minutes.people} />
        {minutes.canEdit && <button type="button" className="btn" disabled={busy} onClick={startEdit}>
          {minutes.entries.length ? 'Тэмдэглэл засах' : 'Тэмдэглэл хөтлөх'}
        </button>}
      </>}
    </>}
  </section>
}
