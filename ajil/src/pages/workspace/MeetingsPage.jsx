import { useCallback, useEffect, useRef, useState } from 'react'
import { api } from '../../services/apiClient.js'
import { Icon } from '../../components/ui/index.jsx'
import MultiAssigneeSelect from '../../components/jobs/MultiAssigneeSelect.jsx'
import { formatDisplayDate } from '../../utils/dates.js'
import MeetingMinutes from './MeetingMinutes.jsx'
import MeetingPolls from './MeetingPolls.jsx'

const formatDate = value => formatDisplayDate(value, true)
const participantLabels = {
  legend: 'Хурлын оролцогчид',
  description: 'Сонгосон хэлтсийн идэвхтэй гишүүдийг оролцогчоор нэмнэ.',
  searchPlaceholder: 'Нэр, хэлтэс, албан тушаал',
  total: count => `Сонгосон оролцогчид · ${count}`,
}

function inputDateTime(value) {
  if (!value) return ''
  const date = new Date(value)
  const localTime = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return localTime.toISOString().slice(0, 16)
}

function MeetingDetails({ meeting }) {
  return <div className="space-y-3">
    <h2 className="break-words text-xl font-semibold text-ink">{meeting.title}</h2>
    <dl className="flex flex-wrap gap-x-8 gap-y-3 text-sm">
      <div><dt className="text-slate-500">Хурлын тов</dt><dd className="font-medium">{formatDate(meeting.startsAt)}</dd></div>
      {meeting.location && <div className="min-w-0"><dt className="text-slate-500">Байршил</dt><dd className="break-words font-medium">{meeting.location}</dd></div>}
    </dl>
    {meeting.agenda && <div className="border-t border-divider pt-3">
      <h3 className="text-sm font-semibold">Хэлэлцэх асуудал</h3>
      <p className="mt-1 whitespace-pre-wrap break-words text-sm leading-6 text-slate-700">{meeting.agenda}</p>
    </div>}
  </div>
}

function MeetingForm({ workspaceId, meeting, onSave, onCancel }) {
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [options, setOptions] = useState({})
  const [attempt, setAttempt] = useState(0)
  const [participantIds, setParticipantIds] = useState(() => (meeting?.participants ?? []).map(person => person.id))
  const [departmentIds, setDepartmentIds] = useState([])
  const [participantsChanged, setParticipantsChanged] = useState(false)

  useEffect(() => {
    let active = true
    api.meetingParticipantOptions(workspaceId)
      .then(data => { if (active) setOptions({ data }) })
      .catch(() => { if (active) setOptions({ error: true }) })
    return () => { active = false }
  }, [workspaceId, attempt])

  const members = options.data?.members ?? []
  const availableIds = new Set(members.map(person => person.id))
  const previousParticipants = meeting?.participants?.filter(person => !availableIds.has(person.id)) ?? []

  const submit = async event => {
    event.preventDefault()
    if (saving) return
    const form = new FormData(event.currentTarget)
    const title = form.get('title').trim()
    const startsAt = new Date(form.get('startsAt'))
    if (!title || Number.isNaN(startsAt.getTime())) {
      setError('Хурлын нэр болон товыг оруулна уу.')
      return
    }
    setError('')
    setSaving(true)
    try {
      await onSave({
        title, startsAt: startsAt.toISOString(), location: form.get('location').trim(), agenda: form.get('agenda').trim(),
        ...(participantsChanged && { participantIds, participantDepartmentIds: departmentIds }),
      })
    } catch (e) {
      setError(e.message)
      setSaving(false)
    }
  }

  return <form className="card space-y-4" onSubmit={submit}>
    <h2 className="text-lg font-semibold text-ink">{meeting ? 'Хурлын мэдээлэл засах' : 'Хурал нэмэх'}</h2>
    <fieldset className="grid gap-4 sm:grid-cols-2" disabled={saving}>
      <label className="space-y-1 text-sm font-medium sm:col-span-2">
        <span>Хурлын нэр</span>
        <input className="input" name="title" required maxLength={150} defaultValue={meeting?.title} />
      </label>
      <label className="space-y-1 text-sm font-medium">
        <span>Хурлын тов</span>
        <input className="input" name="startsAt" type="datetime-local" required defaultValue={inputDateTime(meeting?.startsAt)} />
      </label>
      <label className="space-y-1 text-sm font-medium">
        <span>Байршил</span>
        <input className="input" name="location" maxLength={200} defaultValue={meeting?.location} />
      </label>
      <label className="space-y-1 text-sm font-medium sm:col-span-2">
        <span>Хэлэлцэх асуудал</span>
        <textarea className="input" name="agenda" maxLength={4000} defaultValue={meeting?.agenda} />
      </label>
    </fieldset>
    {options.error && <div className="flex flex-wrap items-center gap-2">
      <p role="alert" className="text-sm text-red-700">Оролцогчдын жагсаалт ачаалсангүй.</p>
      <button type="button" className="btn-ghost" disabled={saving} onClick={() => { setOptions({}); setAttempt(value => value + 1) }}>Дахин ачаалах</button>
    </div>}
    {!options.data && !options.error && <p role="status" className="text-sm text-slate-500">Оролцогчдын жагсаалт ачаалж байна…</p>}
    {options.data && <MultiAssigneeSelect
      users={[...members, ...previousParticipants]}
      departments={options.data.departments}
      selectedUserIds={participantIds}
      selectedDepartmentIds={departmentIds}
      onUsersChange={ids => { setParticipantIds(ids); setParticipantsChanged(true) }}
      onDepartmentsChange={ids => { setDepartmentIds(ids); setParticipantsChanged(true) }}
      labels={participantLabels}
      disabled={saving}
    />}
    {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
    <div className="flex flex-wrap gap-2">
      <button className="btn" type="submit" disabled={saving}>{saving ? 'Хадгалж байна…' : 'Хадгалах'}</button>
      <button className="btn-ghost" type="button" disabled={saving} onClick={onCancel}>Болих</button>
    </div>
  </form>
}

function MeetingQr({ workspaceId, meetingId }) {
  const [result, setResult] = useState({})
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    let url
    api.meetingQr(workspaceId, meetingId).then(blob => {
      if (!active) return
      url = URL.createObjectURL(blob)
      setResult({ url })
    }).catch(e => { if (active) setResult({ error: e.message }) })
    return () => {
      active = false
      if (url) URL.revokeObjectURL(url)
    }
  }, [workspaceId, meetingId, attempt])

  if (result.error) return <div className="space-y-2">
    <p role="alert" className="text-sm text-red-700">{result.error}</p>
    <button type="button" className="btn-ghost" onClick={() => { setResult({}); setAttempt(value => value + 1) }}>QR дахин ачаалах</button>
  </div>
  if (!result.url) return <p role="status" className="text-sm text-slate-500">QR код ачаалж байна…</p>
  return <div className="space-y-2">
    <img src={result.url} width="360" height="360" className="h-auto w-full max-w-80 rounded-lg border border-divider bg-white" alt="Хурлын ирц бүртгүүлэх QR код" />
    <p className="text-sm text-slate-600">Утасныхаа камераар уншуулж, ERP-д нэвтрээд ирцээ баталгаажуулна уу.</p>
    <a className="btn-ghost inline-flex" href={result.url} download={`meeting-${meetingId}-qr.png`}>QR зураг татах</a>
  </div>
}

function AttendancePanel({ workspaceId, meeting, onChange }) {
  const [minutes, setMinutes] = useState('60')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [roster, setRoster] = useState({})
  const [revision, setRevision] = useState(0)
  const [now, setNow] = useState(Date.now)
  const until = meeting.attendanceUntil ? Date.parse(meeting.attendanceUntil) : 0
  const open = until > now

  useEffect(() => {
    const remaining = until - Date.now()
    if (remaining <= 0) {
      setNow(Date.now())
      return
    }
    const timeout = window.setTimeout(() => setNow(Date.now()), remaining + 20)
    return () => window.clearTimeout(timeout)
  }, [until])

  useEffect(() => {
    let active = true
    let timeout
    const load = async () => {
      try {
        const data = await api.meetingAttendance(workspaceId, meeting.id)
        if (active) setRoster({ data })
      } catch (e) {
        if (active) setRoster(current => ({ ...current, error: e.message }))
      }
      if (active && open) timeout = window.setTimeout(load, 5000)
    }
    load()
    return () => {
      active = false
      window.clearTimeout(timeout)
    }
  }, [workspaceId, meeting.id, revision, open])

  const changeWindow = async event => {
    event.preventDefault()
    if (busy) return
    setBusy(true)
    setError('')
    try {
      const updated = open
        ? await api.closeMeetingAttendance(workspaceId, meeting.id)
        : await api.openMeetingAttendance(workspaceId, meeting.id, Number(minutes))
      setNow(Date.now())
      onChange(updated)
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return <div className="grid gap-4 lg:grid-cols-2">
    <section className="card min-w-0 space-y-3">
      <h3 className="font-semibold text-ink">QR бүртгэл</h3>
      <form className="flex flex-wrap items-end gap-2" onSubmit={changeWindow}>
        {open ? <p className="w-full text-sm text-emerald-700">Ирц бүртгэх хугацаа {formatDate(meeting.attendanceUntil)} хүртэл</p>
          : <label className="space-y-1 text-sm font-medium">
            <span>Бүртгэх хугацаа (минут)</span>
            <input type="number" className="input" min={5} max={720} required value={minutes} disabled={busy} onChange={event => setMinutes(event.target.value)} />
          </label>}
        <button className={open ? 'btn-ghost' : 'btn'} type="submit" disabled={busy}>{open ? 'Ирц хаах' : 'QR бүртгэл нээх'}</button>
      </form>
      {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
      {open && <MeetingQr key={meeting.attendanceUntil} workspaceId={workspaceId} meetingId={meeting.id} />}
    </section>
    <section className="card min-w-0 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="font-semibold text-ink">Бүртгэгдсэн ирц{roster.data && ` (${roster.data.length})`}</h3>
        <button type="button" className="btn-ghost" aria-label="Ирцийн жагсаалт шинэчлэх" onClick={() => setRevision(value => value + 1)}>Шинэчлэх</button>
      </div>
      {roster.error && <p role="alert" className="text-sm text-red-700">{roster.error}</p>}
      {!roster.error && !roster.data && <p role="status" className="text-sm text-slate-500">Ирц ачаалж байна…</p>}
      {roster.data?.length === 0 && <p className="text-sm text-slate-500">Одоогоор ирц бүртгэгдээгүй байна.</p>}
      {!!roster.data?.length && <ul className="divide-y divide-divider">
        {roster.data.map(person => <li key={person.userId} className="flex flex-wrap justify-between gap-x-3 gap-y-1 py-2 text-sm">
          <span className="min-w-0 break-words font-medium">{person.name}</span>
          <time className="text-slate-600" dateTime={person.checkedInAt}>{formatDate(person.checkedInAt)}</time>
        </li>)}
      </ul>}
    </section>
  </div>
}

export default function MeetingsPage({ workspaceId, canManage, userId, onEditingMinutesChange }) {
  const [meetings, setMeetings] = useState(null)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [selectedId, setSelectedId] = useState(null)
  const [formOpen, setFormOpen] = useState(false)
  const editingMinutes = useRef(false)
  const setEditingMinutes = useCallback(editing => {
    editingMinutes.current = editing
    onEditingMinutesChange(editing)
  }, [onEditingMinutesChange])
  const [openingId, setOpeningId] = useState(null)
  const selected = meetings?.find(meeting => meeting.id === selectedId)
  const isRecorder = meeting => meeting.minutesRecorderId != null && String(meeting.minutesRecorderId) === String(userId)

  useEffect(() => {
    let active = true
    api.meetings(workspaceId).then(data => { if (active) setMeetings(data) })
      .catch(e => { if (active) setError(e.message) })
    return () => { active = false }
  }, [workspaceId, revision])

  const apply = meeting => {
    setMeetings(current => [...(current || []).filter(item => item.id !== meeting.id), meeting]
      .sort((a, b) => Date.parse(b.startsAt) - Date.parse(a.startsAt) || b.id - a.id))
  }

  const save = async details => {
    const updated = selected ? await api.updateMeeting(workspaceId, selected.id, details) : await api.createMeeting(workspaceId, details)
    apply(updated)
    setSelectedId(updated.id)
    setFormOpen(false)
  }

  const openMeeting = async id => {
    if (openingId !== null) return
    setOpeningId(id)
    setError('')
    try {
      apply(await api.meeting(workspaceId, id))
      setSelectedId(id)
    } catch (e) {
      setError(e.message)
    } finally {
      setOpeningId(null)
    }
  }

  const leaveMeetingDetails = action => {
    if (!editingMinutes.current || window.confirm('Хадгалаагүй тэмдэглэл байна. Энэ хэсгээс гарах уу?')) action()
  }

  if (formOpen) return <MeetingForm workspaceId={workspaceId} meeting={selected} onSave={save} onCancel={() => setFormOpen(false)} />
  if (selected) return <div className="space-y-4">
    <div className="flex flex-wrap justify-between gap-2">
      <button type="button" className="btn-ghost" onClick={() => leaveMeetingDetails(() => setSelectedId(null))}>Бүх хурал</button>
      {canManage && <button type="button" className="btn-ghost" onClick={() => leaveMeetingDetails(() => setFormOpen(true))}>Засах</button>}
    </div>
    <section className="card space-y-3">
      <MeetingDetails meeting={selected} />
      <div className="border-t border-divider pt-3">
        <h3 className="text-sm font-semibold">Хурлын оролцогчид{selected.participants?.length > 0 && ` (${selected.participants.length})`}</h3>
        {selected.participants?.length > 0
          ? <ul className="mt-2 grid gap-x-4 gap-y-1 text-sm text-slate-700 sm:grid-cols-2">
            {selected.participants.map(person => <li key={person.id} className="break-words">{person.fullName}</li>)}
          </ul>
          : <p className="mt-1 text-sm text-slate-500">Оролцогч томилоогүй байна.</p>}
      </div>
      {selected.checkedInAt && <p className="text-sm font-medium text-emerald-700">Ирц бүртгэгдсэн · {formatDate(selected.checkedInAt)}</p>}
    </section>
    {canManage && <AttendancePanel key={selected.id} workspaceId={workspaceId} meeting={selected} onChange={apply} />}
    <MeetingPolls key={selected.id} workspaceId={workspaceId} meetingId={selected.id} canManage={canManage} />
    {(canManage || isRecorder(selected)) && <MeetingMinutes
      key={selected.id}
      workspaceId={workspaceId}
      meetingId={selected.id}
      canManage={canManage}
      onEditingChange={setEditingMinutes}
      onRecorderChange={recorderId => setMeetings(current => current.map(meeting => meeting.id === selected.id
        ? { ...meeting, minutesRecorderId: recorderId }
        : meeting))}
    />}
  </div>

  return <div className="space-y-4">
    {meetings && <div className="flex flex-wrap gap-2">
      {canManage && <button type="button" className="btn" disabled={openingId !== null} onClick={() => setFormOpen(true)}>
        <Icon n="plus" className="mr-1 h-4 w-4" />Хурал нэмэх
      </button>}
      <button type="button" className="btn-ghost" disabled={openingId !== null} onClick={() => { setMeetings(null); setError(''); setRevision(value => value + 1) }}>Шинэчлэх</button>
    </div>}
    {error && <div className="card space-y-2">
      <p role="alert" className="text-sm text-red-700">{error}</p>
      <button type="button" className="btn-ghost" onClick={() => { setError(''); setRevision(value => value + 1) }}>Дахин ачаалах</button>
    </div>}
    {!error && !meetings && <p role="status" className="card text-sm text-slate-500">Хурлуудыг ачаалж байна…</p>}
    {meetings?.length === 0 && <p className="card text-sm text-slate-500">Хурал бүртгэгдээгүй байна.</p>}
    {!!meetings?.length && <ul className="grid gap-3 sm:grid-cols-2">
      {meetings.map(meeting => <li key={meeting.id} className="min-w-0">
        <button className="card flex h-full w-full items-start gap-3 text-left hover:border-blue-400" type="button"
          disabled={openingId !== null} aria-busy={openingId === meeting.id} onClick={() => openMeeting(meeting.id)}>
          <span className="grid h-10 w-10 shrink-0 place-items-center rounded-lg bg-blue-50 text-blue-700"><Icon n="calendar" size="sm" /></span>
          <span className="min-w-0">
            <span className="block break-words font-semibold text-ink">{meeting.title}</span>
            <time className="mt-1 block text-sm text-slate-600" dateTime={meeting.startsAt}>{formatDate(meeting.startsAt)}</time>
            {meeting.location && <span className="mt-1 block break-words text-sm text-slate-600">{meeting.location}</span>}
            {meeting.checkedInAt && <span className="mt-2 inline-block text-sm font-medium text-emerald-700">Ирц бүртгэгдсэн</span>}
            {isRecorder(meeting) && <span className="mt-2 block text-sm font-medium text-blue-700">Та тэмдэглэл хөтөлнө</span>}
          </span>
        </button>
      </li>)}
    </ul>}
  </div>
}

export function MeetingCheckInPage({ scan, onBack }) {
  const { workspaceId, meetingId, token } = scan
  const [meeting, setMeeting] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [revision, setRevision] = useState(0)
  const [unavailable, setUnavailable] = useState(false)

  useEffect(() => {
    let active = true
    api.previewMeetingCheckIn(workspaceId, meetingId, token).then(data => {
      if (active) {
        setMeeting(data)
        setUnavailable(false)
      }
    })
      .catch(e => { if (active) setError(e.message) })
    return () => { active = false }
  }, [workspaceId, meetingId, revision, token])

  const checkIn = async () => {
    if (busy) return
    setBusy(true)
    setError('')
    try {
      setMeeting(await api.checkInToMeeting(workspaceId, meetingId, token))
      setError('')
    } catch (e) {
      if ([400, 403, 409].includes(e.status)) setUnavailable(true)
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return <div className="space-y-4">
  <section className="card max-w-xl space-y-4" aria-label="Хурлын ирц">
    {meeting && <MeetingDetails meeting={meeting} />}
    {error && !meeting?.checkedInAt && <p role="alert" className="text-sm text-red-700">{error}</p>}
    {!error && !meeting && <p role="status" className="text-sm text-slate-500">Хурлын мэдээлэл ачаалж байна…</p>}
    {meeting?.checkedInAt && <p role="status" className="rounded-lg bg-emerald-50 p-3 text-sm font-medium text-emerald-800">
      Таны ирц бүртгэгдсэн. {formatDate(meeting.checkedInAt)}
    </p>}
    <div className="flex flex-wrap gap-2">
      {meeting && !meeting.checkedInAt && !unavailable && <button className="btn" type="button" disabled={busy} onClick={checkIn}>
        {busy ? 'Бүртгэж байна…' : 'Ирцээ баталгаажуулах'}
      </button>}
      {!meeting?.checkedInAt && error && (unavailable || !meeting) &&
        <button className="btn" type="button" disabled={busy} onClick={() => { setMeeting(null); setError(''); setRevision(value => value + 1) }}>Дахин шалгах</button>}
      <button className="btn-ghost" type="button" onClick={onBack}>Буцах</button>
    </div>
  </section>
  {meeting?.checkedInAt && <MeetingPolls workspaceId={workspaceId} meetingId={meetingId} />}
  </div>
}
