import { useEffect, useRef, useState } from 'react'
import { Badge, Button } from '../ui/index.jsx'
import AttachmentPreview from '../ui/AttachmentPreview.jsx'
import useAsyncAction from '../../hooks/useAsyncAction.js'
import { ATTACHMENT_ACCEPT, ATTACHMENT_HINT } from '../../utils/attachments.js'
import CancelJobAction from './CancelJobAction.jsx'
import AssigneeSelect from './AssigneeSelect.jsx'

/* ─── Тогтмолууд ─────────────────────────────────── */
const DIR_ROLES = ['director', 'admin']

/* ─── Туслах ────────────────────────────────────── */
function pick(...values) {
  return values.find((v) => v !== undefined && v !== null && v !== '') || null
}

function formatDate(value) {
  if (!value) return null
  const d = new Date(value)
  if (isNaN(d)) return value
  return d.toLocaleDateString('mn-MN', { year: 'numeric', month: '2-digit', day: '2-digit' })
}

/* ─── Дэд: буцах товчлуур ───────────────────────── */
function BackButton({ onClick }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-sm font-medium text-slate-600 outline-none transition-colors hover:bg-slate-100 hover:text-ink focus-visible:ring-2 focus-visible:ring-brand/40"
    >
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="h-4 w-4" aria-hidden="true">
        <path d="m15 18-6-6 6-6" />
      </svg>
      Буцах
    </button>
  )
}

/* ─── Дэд: толгой ───────────────────────────────── */
function JobHeader({ task }) {
  return (
    <header className="border-b border-divider bg-linear-to-r from-blue-50 via-white to-slate-50 px-5 py-6 sm:px-8">
      <div className="flex flex-wrap items-center gap-2">
        <Badge s={task.status} />
        {task.isPublic && <span className="badge badge-brand">Бүх нийтийн ажил</span>}
        {task.confirmed && (
          <span className="badge badge-success">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" className="h-3 w-3" aria-hidden="true">
              <path d="M20 6 9 17l-5-5" />
            </svg>
            Баталгаажсан
          </span>
        )}
      </div>

      {task.desc && (
        <p className="mt-4 max-w-3xl whitespace-pre-wrap break-words text-sm leading-7 text-slate-700">
          {task.desc}
        </p>
      )}
    </header>
  )
}

/* ─── Дэд: мета мэдээлэл ────────────────────────── */
function MetaItem({ label, value, mono = false }) {
  const empty = !value
  return (
    <div className="rounded-xl border border-divider bg-slate-50/80 p-3">
      <dt className="text-xs text-slate-500">{label}</dt>
      <dd className={`mt-1.5 break-words text-sm font-semibold ${empty ? 'text-slate-400' : 'text-slate-800'} ${mono ? 'font-mono' : ''}`}>
        {value || '—'}
      </dd>
    </div>
  )
}

function MetaGrid({ task, creator, confirmer }) {
  const items = [
    { label: 'Ажлын код', value: task.code, mono: true },
    { label: 'Бүртгэсэн огноо', value: formatDate(task.created) },
    { label: 'Хариуцах нэгж', value: pick(task.departmentName, task.department?.name) },
    { label: 'Үүсгэсэн хэрэглэгч', value: pick(creator?.fullName, task.createdByName) },
    { label: 'Холбоотой хүсэлт', value: task.requestId ? `#${task.requestId}` : null, mono: true },
    { label: 'Хүлээн авсан', value: task.accepted ? formatDate(task.acceptedAt) || 'Хүлээн авсан' : null },
    { label: 'Баталгаажсан огноо', value: task.confirmed ? formatDate(task.confirmedAt) : null },
    { label: 'Баталгаажуулсан', value: pick(task.confirmedByName, confirmer?.fullName) },
    { label: 'Сүүлд шинэчилсэн', value: formatDate(task.updatedAt) },
  ].filter(item => item.value)

  return (
    <details className="group rounded-xl border border-divider">
      <summary className="cursor-pointer px-4 py-3 text-sm font-medium text-slate-600 outline-none focus-visible:ring-2 focus-visible:ring-brand">Нэмэлт мэдээлэл</summary>
      <dl className="grid gap-2 px-4 pb-4 sm:grid-cols-2">
        {items.map((item) => (
          <MetaItem key={item.label} {...item} />
        ))}
      </dl>
    </details>
  )
}

function FilesSection({ files = [], onPreview, onDownload, loading, error }) {
  if (!files.length && !loading && !error) return null
  return (
    <section className="space-y-3">
      <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Хавсаргасан файл</h3>
      {files.length > 0 ? (
        <div className="grid gap-2 sm:grid-cols-2">
          {files.map((file, index) => (
            <AttachmentPreview
              key={file.id || `${file.name || 'file'}-${index}`}
              file={file}
              index={index}
              onPreview={onPreview}
              onDownload={onDownload}
            />
          ))}
        </div>
      ) : (
        <p className="text-sm text-slate-500">
          {loading ? 'Хавсралт ачаалж байна…' : error ? 'Хавсралтын жагсаалт ачаалсангүй.' : 'Хавсаргасан файл байхгүй'}
        </p>
      )}
    </section>
  )
}

function StatusButtons({ current, onChange, task, busy }) {
  const statuses = [
    { value: 'progress', label: 'Хийгдэж байна' },
    { value: 'done', label: 'Дууссан' },
  ]
  return (
    <div className="flex flex-wrap gap-2">
      {statuses.map(({ value, label }) => (
        <Button
          key={value}
          variant={current === value ? 'primary' : 'secondary'}
          disabled={busy || current === value}
          onClick={() => onChange(task, value)}
        >
          {label}
        </Button>
      ))}
    </div>
  )
}

function UploadSection({ task, onUpload }) {
  const [file, setFile] = useState(null)
  const inputRef = useRef(null)
  const action = useAsyncAction()

  const upload = async () => {
    if (!file || action.busy) return
    const result = await action.run(() => onUpload(task, file))
    if (result !== false && result !== null) {
      setFile(null)
      if (inputRef.current) inputRef.current.value = ''
    }
  }

  return (
    <details className="rounded-xl border border-divider">
      <summary className="cursor-pointer px-4 py-3 text-sm font-medium text-slate-600 outline-none focus-visible:ring-2 focus-visible:ring-brand">Файл нэмэх</summary>
      <div className="space-y-3 px-4 pb-4">
      <div className="flex flex-wrap items-center gap-2">
        <input
          ref={inputRef}
          aria-label="Ажилд хавсаргах файл"
          disabled={action.busy}
          type="file"
          accept={ATTACHMENT_ACCEPT}
          onChange={event => setFile(event.target.files?.[0] || null)}
          className="block min-w-0 max-w-full text-sm text-slate-600 file:mr-3 file:rounded-lg file:border-0 file:bg-slate-100 file:px-3 file:py-2 file:text-sm file:font-medium file:text-slate-700"
        />
        <Button disabled={!file || action.busy} loading={action.busy} onClick={upload}>
          {action.busy ? 'Хавсаргаж байна…' : 'Хавсаргах'}
        </Button>
      </div>
      {action.error && <p role="alert" className="text-sm text-danger">{action.error}</p>}
      <p className="text-xs leading-5 text-slate-500">{ATTACHMENT_HINT}</p>
      </div>
    </details>
  )
}

function LogsSection({ logs = [], loading, error }) {
  return (
    <details className="rounded-2xl border border-divider bg-white">
      <summary className="cursor-pointer px-5 py-4 text-sm font-medium text-slate-600 outline-none focus-visible:ring-2 focus-visible:ring-brand">Үйлдлийн түүх{logs.length > 0 ? ` (${logs.length})` : ''}</summary>
      <div className="px-5 pb-4">
      {logs.length > 0 ? (
        <ul className="mt-3 divide-y divide-divider">
          {logs.map((log, index) => (
            <li key={log.id || index} className="py-3 text-sm text-slate-600">
              <div className="font-medium text-slate-800">{log.action === 'CANCELLED' ? 'Ажил цуцлагдсан' : log.action || log.message || log.status || 'Үйлдэл'}</div>
              {(log.createdAt || log.created) && (
                <div className="mt-1 text-xs text-slate-500">{formatDate(log.createdAt || log.created)}</div>
              )}
              {(log.note || log.comment) && <div className="mt-1 whitespace-pre-wrap text-xs text-slate-500">{log.note || log.comment}</div>}
            </li>
          ))}
        </ul>
      ) : (
        <p className="mt-3 text-sm text-slate-500">{loading ? 'Үйлдлийн түүх ачаалж байна…' : error ? 'Үйлдлийн түүх ачаалсангүй.' : 'Үйлдлийн түүх байхгүй.'}</p>
      )}
      </div>
    </details>
  )
}

/* ─── Гол компонент ────────────────────────────── */
function PublicDiscussion({ task, logs, loading, error, onComment, onReload }) {
  const [text, setText] = useState('')
  const action = useAsyncAction()
  const comments = logs.filter(log => log.action === 'COMMENT')
  return <section className="card space-y-3" aria-label="Ажлын сэтгэгдэл">
    <h3 className="font-semibold text-ink">Сэтгэгдэл</h3>
    <p className="text-xs text-slate-500">Байгууллагын бүх гишүүн энэ ажилд оролцож болно. Ажлын төлөвийг хариуцсан ажилтан өөрчилнө.</p>
    {loading ? <p role="status" className="text-sm text-slate-500">Сэтгэгдэл ачаалж байна…</p> : error ? <p role="alert" className="text-sm text-red-700">Сэтгэгдэл ачаалсангүй.</p> : comments.length ? <ul className="space-y-3">
      {comments.map(log => <li key={log.id} className="rounded-xl bg-slate-50 p-3 text-sm">
        <p className="text-xs text-slate-500">{log.userName || 'Гишүүн'} · {formatDate(log.createdAt)}</p>
        <p className="mt-1 whitespace-pre-wrap break-words">{log.comment}</p>
      </li>)}
    </ul> : <p className="text-sm text-slate-500">Одоогоор сэтгэгдэл алга.</p>}
    {onComment && <form className="space-y-2" onSubmit={event => {
      event.preventDefault()
      if (!text.trim() || action.busy) return
      action.run(async () => {
        if (await onComment(task, text.trim())) { setText(''); onReload() }
      })
    }}>
      <label className="block text-sm font-medium">Сэтгэгдэл бичих<textarea className="input mt-1 min-h-24" maxLength={2000} value={text} disabled={action.busy} onChange={event => setText(event.target.value)} /></label>
      <Button type="submit" disabled={!text.trim() || action.busy} loading={action.busy}>Илгээх</Button>
      {action.error && <p role="alert" className="text-sm text-red-700">{action.error}</p>}
    </form>}
  </section>
}

export default function JobDetails({
  t,
  me,
  users = [],
  onLoadExtras,
  onDownloadFile,
  onPreviewFile,
  onAccept,
  onAssign,
  onStatusChange,
  onConfirm,
  onCancel,
  onUpload,
  onComment,
  onBack,
}) {
  const [extras, setExtras] = useState({ files: [], logs: [] })
  const action = useAsyncAction()
  const [loadError, setLoadError] = useState('')
  const [extrasLoading, setExtrasLoading] = useState(true)
  const [reloadExtras, setReloadExtras] = useState(0)
  const [selectedAssignee, setSelectedAssignee] = useState(String(t.assignedTo || ''))
  const [assigning, setAssigning] = useState(false)
  useEffect(() => { setSelectedAssignee(String(t.assignedTo || '')) }, [t.id, t.assignedTo])

  const isDir = DIR_ROLES.includes(me?.role)
  const assignedTo = t.assignedTo?.id
    ?? t.assignedTo?.userId
    ?? t.assignedTo
    ?? t.assignee?.id
    ?? t.assignee?.userId
    ?? t.assignee
    ?? null
  const isAssignedWorker = !assignedTo || String(assignedTo) === String(me?.id)
  const canWork = isAssignedWorker && t.status !== 'cancelled'
  const canAssign = ['director', 'admin', 'supporter'].includes(me?.role) && !t.accepted && !t.confirmed && t.status === 'new'
  const canUpload = t.status !== 'cancelled' && (t.isPublic || ['director', 'admin', 'supporter'].includes(me?.role) || (assignedTo && String(assignedTo) === String(me?.id)))
  const canCancel = ['director', 'supporter'].includes(me?.role) && !t.confirmed && ['new', 'progress'].includes(t.status)

  const creator = users.find((u) => String(u.id) === String(t.createdById ?? t.createdBy))
  const assignee = users.find((u) => String(u.id) === String(t.assignedTo))
  const confirmer = users.find((u) => String(u.id) === String(t.confirmedById ?? t.confirmedBy))

  /* Extras ачаалах */
  useEffect(() => {
    let alive = true
    setLoadError('')
    setExtrasLoading(true)
    ;(async () => {
      try {
        const data = await onLoadExtras(t.id)
        if (alive && data) {
          setExtras({ files: [], logs: [], ...data })
          setLoadError(data.error || '')
        }
      } catch (e) {
        if (alive) {
          setLoadError(e?.message || 'Нэмэлт мэдээлэл ачаалж чадсангүй.')
          setExtras({ files: [], logs: [], filesError: true, logsError: true })
        }
      } finally {
        if (alive) setExtrasLoading(false)
      }
    })()
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [t.id, t.status, reloadExtras])

  /* files prop шинэчлэгдэх үед */
  useEffect(() => {
    if (t.files) setExtras((prev) => ({ ...prev, files: t.files }))
  }, [t.files])

  const cancellationReason = extras.logs.find(log => log.action === 'CANCELLED')

  return (
    <div className="w-full min-w-0 space-y-4">
      <BackButton onClick={onBack} />
      <article className="overflow-hidden rounded-2xl border border-divider bg-white shadow-sm">
        <JobHeader task={t} />
        <div className="grid items-start gap-5 px-5 py-5 sm:px-7 sm:py-6 xl:grid-cols-[minmax(0,1.6fr)_minmax(280px,1fr)]"><div className="min-w-0 space-y-4">
          <dl className="grid gap-3 sm:grid-cols-2">
            <MetaItem label="Хариуцсан ажилтан" value={pick(t.assignedToName, assignee?.fullName) || 'Томилоогүй'} />
            <MetaItem label="Дуусгах хугацаа" value={formatDate(t.due) || 'Товлоогүй'} />
          </dl>

          {canWork && !t.accepted && t.status === 'new' && onAccept && <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-blue-100 bg-blue-50 p-4">
            <p className="text-sm text-slate-600">Ажлаа эхлэхийн өмнө хүлээн авна уу.</p>
            <Button loading={action.busy} onClick={() => action.run(() => onAccept(t))}>Ажил хүлээн авах</Button>
          </div>}
          {canWork && t.accepted && !t.confirmed && onStatusChange && <section className="space-y-2">
            <h3 className="text-xs font-medium text-slate-500">Ажлын явц</h3>
            <StatusButtons current={t.status} busy={action.busy} onChange={(task, status) => action.run(() => onStatusChange(task, status))} task={t} />
          </section>}
          {isDir && t.status === 'done' && !t.confirmed && onConfirm && <Button loading={action.busy} onClick={() => action.run(() => onConfirm(t))}>Ажил дууссаныг зөвшөөрөх</Button>}

          {t.status === 'cancelled' && <div role="status" className="rounded-xl bg-slate-50 p-4 text-sm text-slate-600">
            <p>Энэ ажил цуцлагдсан.</p>
            {(cancellationReason?.comment || cancellationReason?.note) && <p className="mt-2 whitespace-pre-wrap break-words">Шалтгаан: {cancellationReason.comment || cancellationReason.note}</p>}
          </div>}

          <FilesSection files={extras.files} onPreview={onPreviewFile} onDownload={onDownloadFile} loading={extrasLoading} error={extras.filesError} />
          {canUpload && onUpload && <UploadSection key={t.id} task={t} onUpload={onUpload} />}

          </div><aside className="min-w-0 space-y-3" aria-label="Ажлын тохиргоо">
          {canAssign && onAssign && <details key={`assign-${t.id}`} open={!assignedTo} className="rounded-xl border border-divider">
            <summary className="cursor-pointer px-4 py-3 text-sm font-medium text-slate-600 outline-none focus-visible:ring-2 focus-visible:ring-brand">{assignedTo ? 'Хариуцагч өөрчлөх' : 'Хариуцсан ажилтан томилох'}</summary>
            <div className="flex flex-wrap items-end gap-3 px-4 pb-4">
              <div className="min-w-0 flex-1 text-sm text-slate-600">
                <AssigneeSelect users={users} value={selectedAssignee} disabled={assigning || action.busy} required onChange={e => setSelectedAssignee(e.target.value)} />
              </div>
              <Button disabled={assigning || action.busy || !selectedAssignee || String(assignedTo || '') === selectedAssignee} onClick={() => action.run(async () => {
                setAssigning(true)
                try { return await onAssign(t, selectedAssignee) } finally { setAssigning(false) }
              })}>{assigning ? 'Хадгалж байна…' : 'Хариуцуулах'}</Button>
            </div>
          </details>}

          <MetaGrid task={t} creator={creator} confirmer={confirmer} />
          {canCancel && onCancel && <details key={`actions-${t.id}`} className="rounded-xl border border-divider">
            <summary className="cursor-pointer px-4 py-3 text-sm font-medium text-slate-600 outline-none focus-visible:ring-2 focus-visible:ring-brand">Бусад үйлдэл</summary>
            <div className="px-4 pb-4"><CancelJobAction task={t} onCancel={onCancel} /></div>
          </details>}
          {action.error && <p role="alert" className="page-message is-error">{action.error}</p>}
          {loadError && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 px-3.5 py-3 text-sm text-red-700">
            {loadError}
            <button type="button" className="btn-ghost mt-2" disabled={extrasLoading} onClick={() => setReloadExtras(value => value + 1)}>Дахин ачаалах</button>
          </div>}
          </aside>
        </div>
      </article>
      {t.isPublic && <PublicDiscussion key={t.id} task={t} logs={extras.logs} loading={extrasLoading} error={extras.logsError} onComment={onComment} onReload={() => setReloadExtras(value => value + 1)} />}
      <LogsSection logs={extras.logs.filter(log => log.action !== 'COMMENT')} loading={extrasLoading} error={extras.logsError} />
    </div>
  )
}

