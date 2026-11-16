import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Field, userName } from '../ui/index.jsx'
import AttachmentPreview from '../ui/AttachmentPreview.jsx'
import useAsyncAction from '../../hooks/useAsyncAction.js'
import { formatDisplayDate } from '../../utils/dates.js'
import { ATTACHMENT_ACCEPT, ATTACHMENT_HINT } from '../../utils/attachments.js'

/* ─────────────────────────────────────────────
   Тогтмолууд
   ───────────────────────────────────────────── */
const REQUEST_TYPES = ['Засвар үйлчилгээ', 'Тоног төхөөрөмж', 'Цэвэрлэгээ', 'IT дэмжлэг', 'Бусад']
const URGENCIES = ['Энгийн', 'Яаралтай', 'Нэн яаралтай']

const FILTERS = [
  { value: 'all',      label: 'Бүгд' },
  { value: 'pending',  label: 'Хүлээгдэж буй' },
  { value: 'approved', label: 'Зөвшөөрсөн' },
  { value: 'rejected', label: 'Татгалзсан' },
]

const EMPTY_FORM = {
  title: '',
  desc: '',
  departmentId: '',
  requestType: '',
  urgency: 'Энгийн',
  location: '',
  dueDate: '',
  phone: '',
  files: [],
}

const PAGE_SIZE = 8

const REQUEST_DETAIL_LABELS = {
  'Хүсэлтийн төрөл': 'type',
  'Яаралтай байдал': 'urgency',
  'Байршил': 'location',
  'Хүссэн гүйцэтгэх огноо': 'dueDate',
  'Холбоо барих утас': 'phone',
}

function readRequestDetails(request) {
  const description = String(request.desc || request.description || '')
  const values = {}
  const remaining = []
  description.split(/\r?\n/).forEach((line) => {
    const trimmed = line.trim()
    const detail = Object.entries(REQUEST_DETAIL_LABELS).find(([label]) => trimmed.startsWith(`${label}:`))
    if (detail) values[detail[1]] = trimmed.slice(detail[0].length + 1).trim()
    else if (trimmed) remaining.push(line)
  })
  return {
    description: remaining.join('\n').trim(),
    type: request.requestType || request.type || values.type || '',
    urgency: request.urgency || request.priority || values.urgency || '',
    location: request.location || values.location || '',
    dueDate: request.dueDate || request.requestedDueDate || values.dueDate || '',
    phone: request.phone || request.contactPhone || values.phone || '',
  }
}

/* ─────────────────────────────────────────────
   Туслах
   ───────────────────────────────────────────── */
function pickState(r) {
  if (r.rejected) return 'rejected'
  if (r.approved) return 'approved'
  return 'pending'
}

function stateLabel(r) {
  if (r.rejected) return { text: 'Татгалзсан', cls: 'bg-danger/10 text-danger' }
  if (r.approved) return { text: 'Зөвшөөрсөн', cls: 'bg-success/10 text-success' }
  return { text: 'Хүлээгдэж байна', cls: 'bg-warning/10 text-warning' }
}

function formatFileSize(bytes) {
  if (!bytes) return ''
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`
}

/* ─────────────────────────────────────────────
   Icon
   ───────────────────────────────────────────── */
function Ico({ name, className = 'h-4 w-4' }) {
  const paths = {
    plus: ['M12 5v14', 'M5 12h14'],
    search: ['M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16', 'm21 21-4.35-4.35'],
    close: ['m6 6 12 12', 'm18 6-12 12'],
    check: 'M20 6 9 17l-5-5',
    alert: ['M12 2 2 22h20z', 'M12 9v4', 'M12 17h.01'],
    file: ['M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z', 'M14 2v6h6'],
    download: ['M12 3v12', 'm8 11 4 4 4-4', 'M4 21h16'],
    chat: ['M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z'],
    arrowLeft: ['m15 18-6-6 6-6'],
    arrowRight: ['m9 18 6-6-6-6'],
    inbox: ['M22 12h-6l-2 3h-4l-2-3H2', 'M5.5 5.1 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.5-6.9A2 2 0 0 0 16.7 4H7.3a2 2 0 0 0-1.8 1.1z'],
    user: ['M20 21v-1a5 5 0 0 0-5-5H9a5 5 0 0 0-5 5v1', 'M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8'],
    phone: ['M22 16.9v3a2 2 0 0 1-2.2 2 19.8 19.8 0 0 1-8.6-3 19.5 19.5 0 0 1-6-6 19.8 19.8 0 0 1-3-8.7A2 2 0 0 1 4.1 2h3a2 2 0 0 1 2 1.7c.1.9.4 1.8.7 2.7a2 2 0 0 1-.4 2.1L8.1 9.9a16 16 0 0 0 6 6l1.4-1.4a2 2 0 0 1 2.1-.4c.9.3 1.8.6 2.7.7a2 2 0 0 1 1.7 2z'],
    mapPin: ['M12 22s8-4 8-10a8 8 0 1 0-16 0c0 6 8 10 8 10z', 'M12 13a3 3 0 1 0 0-6 3 3 0 0 0 0 6'],
    calendar: ['M8 2v4', 'M16 2v4', 'M3 10h18', 'M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z'],
    clock: ['M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20', 'M12 6v6l4 2'],
    shield: ['M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z'],
  }[name]
  if (!paths) return null
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" className={className} aria-hidden="true">
      {Array.isArray(paths) ? paths.map((d, i) => <path key={i} d={d} />) : <path d={paths} />}
    </svg>
  )
}

/* ─────────────────────────────────────────────
   Modal
   ───────────────────────────────────────────── */
function Modal({ open, onClose, title, children, size = 'md' }) {
  const ref = useRef(null)
  const closeRef = useRef(onClose)
  closeRef.current = onClose

  useEffect(() => {
    if (!open) return
    const dialog = ref.current
    const previousFocus = document.activeElement
    const prev = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    dialog.showModal()
    dialog.querySelector('input, textarea, select')?.focus()
    return () => {
      if (dialog.open) dialog.close()
      document.body.style.overflow = prev
      if (previousFocus?.isConnected) previousFocus.focus()
    }
  }, [open])

  if (!open) return null

  const sizeCls = { sm: 'max-w-md', md: 'max-w-2xl', lg: 'max-w-3xl' }[size] || 'max-w-2xl'

  return (
    <dialog
      ref={ref}
      aria-label={title}
      className={`request-dialog ${sizeCls}`}
      style={{ animation: 'modal-in .18s ease-out' }}
      onCancel={event => { event.preventDefault(); closeRef.current?.() }}
      onMouseDown={(e) => { if (e.target === e.currentTarget) closeRef.current?.() }}
    >
      <div
        className={`w-full min-w-0 ${sizeCls} overflow-hidden rounded-t-3xl bg-white pb-[env(safe-area-inset-bottom)] shadow-2xl ring-1 ring-black/5 sm:rounded-3xl`}
        style={{ animation: 'panel-in .22s cubic-bezier(.16,1,.3,1)' }}
      >
        <header className="flex items-center justify-between gap-4 border-b border-divider px-5 py-4 sm:px-6">
          <h2 className="text-base font-bold tracking-tight text-ink sm:text-lg">{title}</h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Хаах"
            className="grid h-11 w-11 shrink-0 place-items-center rounded-xl text-slate-400 outline-none transition-colors hover:bg-slate-100 hover:text-slate-600 focus-visible:ring-2 focus-visible:ring-brand/40"
          >
            <Ico name="close" />
          </button>
        </header>
        <div className="max-h-[calc(100dvh-8rem)] overflow-y-auto overscroll-contain">{children}</div>
      </div>
    </dialog>
  )
}

/* ─────────────────────────────────────────────
   Request Form (modal дотор)
   ───────────────────────────────────────────── */
function RequestForm({ form, setForm, onSubmit, onCancel, sending, departments, error }) {
  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value }))

  const addFiles = (e) => {
    const files = Array.from(e.target.files || [])
    setForm((f) => ({ ...f, files: [...f.files, ...files] }))
    e.target.value = ''
  }

  const removeFile = (i) => {
    setForm((f) => ({ ...f, files: f.files.filter((_, idx) => idx !== i) }))
  }

  const canSubmit = !!form.title.trim() && !sending

  return (
    <form onSubmit={(e) => { e.preventDefault(); onSubmit() }} aria-busy={sending}>
      <fieldset disabled={sending}>
      <div className="space-y-5 px-5 py-5 sm:px-6 sm:py-6">
        {/* Үндсэн мэдээлэл */}
        <section className="space-y-4">
          <p className="eyebrow">Үндсэн мэдээлэл</p>

          <Field label="Хүсэлтийн нэр" htmlFor="rf-title" required>
            <input
              id="rf-title"
              className="input"
              placeholder="Жишээ: 305 тоотын гэрэл асахгүй байна"
              value={form.title}
              onChange={set('title')}
              maxLength={200}
              required
            />
          </Field>

          <Field label="Дэлгэрэнгүй тайлбар" htmlFor="rf-desc">
            <textarea
              id="rf-desc"
              className="input min-h-24"
              placeholder="Асуудлын дэлгэрэнгүй тайлбар, шаардлага…"
              value={form.desc}
              onChange={set('desc')}
              rows={4}
              maxLength={2000}
            />
          </Field>
        </section>

        {/* Ангилал */}
        <section className="space-y-4 border-t border-divider pt-5">
          <p className="eyebrow">Ангилал ба түвшин</p>

          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Хүсэлтийн төрөл" htmlFor="rf-type">
              <select id="rf-type" className="input" value={form.requestType} onChange={set('requestType')}>
                <option value="">Төрөл сонгох</option>
                {REQUEST_TYPES.map((t) => <option key={t} value={t}>{t}</option>)}
              </select>
            </Field>

            <Field label="Яаралтай байдал" htmlFor="rf-urgency">
              <select id="rf-urgency" className="input" value={form.urgency} onChange={set('urgency')}>
                {URGENCIES.map((u) => <option key={u} value={u}>{u}</option>)}
              </select>
            </Field>
          </div>
        </section>

        {/* Дэлгэрэнгүй */}
        <section className="space-y-4 border-t border-divider pt-5">
          <p className="eyebrow">Байршил ба холбоо</p>

          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Байршил" htmlFor="rf-location">
              <input
                id="rf-location"
                className="input"
                placeholder="Жишээ: 2-р байр, 305 тоот"
                value={form.location}
                onChange={set('location')}
              />
            </Field>

            <Field label="Хүссэн гүйцэтгэх огноо" htmlFor="rf-due">
              <input
                id="rf-due"
                className="input"
                type="date"
                value={form.dueDate}
                onChange={set('dueDate')}
              />
            </Field>

            <Field label="Холбоо барих утас" htmlFor="rf-phone">
              <input
                id="rf-phone"
                className="input"
                type="tel"
                inputMode="tel"
                placeholder="99112233"
                value={form.phone}
                onChange={set('phone')}
              />
            </Field>

            <Field label="Ажлын ангилал" htmlFor="rf-dept">
              <select id="rf-dept" className="input" value={form.departmentId} onChange={set('departmentId')}>
                <option value="">Ангилал сонгохгүй</option>
                {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            </Field>
          </div>
        </section>

        {/* Файл */}
        <section className="space-y-3 border-t border-divider pt-5">
          <p className="eyebrow">Хавсралт</p>

          <label className="flex cursor-pointer flex-col items-center gap-2 rounded-xl border-2 border-dashed border-divider bg-slate-50/60 px-4 py-6 text-center transition-colors hover:border-brand/40 hover:bg-blue-50/40">
            <input type="file" accept={ATTACHMENT_ACCEPT} multiple disabled={sending} onChange={addFiles} className="sr-only" />
            <span aria-hidden className="grid h-10 w-10 place-items-center rounded-full bg-white text-slate-500 shadow-sm ring-1 ring-slate-200">
              <Ico name="plus" className="h-4 w-4" />
            </span>
            <span className="text-sm font-medium text-ink">Файл сонгох</span>
            <span className="text-xs text-slate-500">{ATTACHMENT_HINT} · Олон файл сонгож болно</span>
          </label>

          {form.files.length > 0 && (
            <ul className="space-y-1.5">
              {form.files.map((file, i) => (
                <li key={`${file.name}-${i}`} className="flex items-center gap-2 rounded-lg border border-divider bg-slate-50/70 px-2.5 py-1.5 text-xs">
                  <Ico name="file" className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                  <span className="min-w-0 flex-1 truncate text-slate-700" title={file.name}>{file.name}</span>
                  <span className="shrink-0 text-slate-400">{formatFileSize(file.size)}</span>
                  <button
                    type="button"
                    onClick={() => removeFile(i)}
                    disabled={sending}
                    aria-label={`${file.name} хасах`}
                    className="grid h-5 w-5 shrink-0 place-items-center rounded-full text-slate-400 transition-colors hover:bg-red-50 hover:text-danger focus-visible:ring-2 focus-visible:ring-red-300"
                  >
                    <Ico name="close" className="h-3 w-3" />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      {/* Footer */}
      {error && <p role="alert" className="mx-5 mb-4 page-message is-error">{error}</p>}
      <footer className="sticky bottom-0 flex flex-wrap gap-2 border-t border-divider bg-white/95 px-5 py-4 backdrop-blur sm:px-6">
        <button type="submit" className="btn flex-1 sm:flex-none" disabled={!canSubmit} aria-busy={sending}>
          {sending ? (
            <>
              <svg className="h-4 w-4 animate-spin" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                <circle cx="12" cy="12" r="10" stroke="currentColor" strokeOpacity=".25" strokeWidth="4" />
                <path d="M22 12a10 10 0 0 0-10-10" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
              </svg>
              Илгээж байна…
            </>
          ) : (
            <>
              <Ico name="check" />
              Хүсэлт илгээх
            </>
          )}
        </button>
        <button type="button" onClick={onCancel} disabled={sending} className="btn-ghost flex-1 sm:flex-none">
          Болих
        </button>
      </footer>
      </fieldset>
    </form>
  )
}

/* ─────────────────────────────────────────────
   Request Card
   ───────────────────────────────────────────── */
function RequestCard({ request, users, isDir, jobsEnabled, note, setNote, onComment, onApprove, onReject, onDownload, onPreview, onLoadFiles }) {
  const action = useAsyncAction()
  const [loadedFiles, setLoadedFiles] = useState(null)
  const [assignedTo, setAssignedTo] = useState('')
  const loadFilesRef = useRef(onLoadFiles)
  loadFilesRef.current = onLoadFiles
  const knownFiles = Array.isArray(request.files) ? request.files : (request.file ? [request.file] : [])
  const hasResolvableFiles = knownFiles.some((file) => typeof file === 'string'
    ? /^https?:\/\//i.test(file)
    : Boolean(file?.id || file?.url || file?.fileUrl || file?.previewUrl))
  useEffect(() => {
    if (hasResolvableFiles || !request.id || !loadFilesRef.current) return undefined
    let active = true
    loadFilesRef.current(request.id).then((result) => {
      const list = Array.isArray(result) ? result : Array.isArray(result?.files) ? result.files : []
      if (active) setLoadedFiles(list.length ? list : knownFiles)
    }).catch(() => { if (active) setLoadedFiles(knownFiles) })
    return () => { active = false }
  }, [request.id])
  const requester = users.find((u) => String(u.id) === String(request.from))
  const files = loadedFiles ?? knownFiles
  const state = stateLabel(request)
  const canAct = isDir && !request.approved && !request.rejected
  const eligibleUsers = users.filter((user) => user.isActive !== false && ['worker', 'supporter'].includes(user.role))
  const details = readRequestDetails(request)
  const detailItems = [
    ['Төрөл', details.type],
    ['Яаралтай байдал', isDir ? '' : details.urgency],
    ['Байршил', details.location],
    ['Хүссэн хугацаа', details.dueDate],
    ['Холбоо барих', details.phone],
  ].filter(([, value]) => value)
  const urgent = /нэн яаралтай/i.test(details.urgency)
  const priorityClass = urgent ? 'bg-danger/10 text-danger' : details.urgency ? 'bg-warning/10 text-warning' : 'bg-slate-100 text-slate-600'
  const departmentName = request.departmentName || request.department?.name
  const requesterName = requester ? userName(requester) : request.requesterName || 'Хүсэлт гаргасан ажилтан'

  return (
    <article className={`card space-y-4 ${isDir ? 'border-l-4 border-l-brand' : ''}`}>
      {/* Толгой */}
      <header className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-slate-500">
          {request.requestCode && (
            <span className="rounded-md bg-slate-100 px-2.5 py-1 font-mono text-xs font-bold text-slate-700">
              {request.requestCode}
            </span>
          )}
          {request.date && <time dateTime={request.date} className="text-xs">Илгээсэн: {formatDisplayDate(request.date, true)}</time>}
        </div>
        <span className={`rounded-full px-2.5 py-1 text-[11px] font-semibold ${state.cls}`}>
          {state.text}
        </span>
      </header>

      {isDir && <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl bg-slate-50 px-3 py-2.5">
        <div className="flex min-w-0 items-center gap-2.5">
          <span className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-info/10 text-info"><Ico name="user" /></span>
          <div className="min-w-0"><p className="truncate text-sm font-semibold text-slate-800">{requesterName}</p><p className="truncate text-xs text-slate-500">{departmentName || 'Нэгж тодорхойгүй'}</p></div>
        </div>
        {details.urgency && <span className={`rounded-full px-2.5 py-1 text-xs font-bold ${priorityClass}`}>{details.urgency}</span>}
      </div>}

      {/* Гарчиг + тайлбар */}
      <div>
        <h3 className="text-base font-bold leading-6 text-ink">{request.title}</h3>
        {details.description && <div className="mt-2 rounded-xl border border-divider bg-white p-3.5"><p className="mb-1 text-[11px] font-bold uppercase tracking-wide text-slate-500">Дэлгэрэнгүй тайлбар</p><p className="whitespace-pre-wrap text-sm leading-6 text-slate-700">{details.description}</p></div>}
      </div>

      {detailItems.length > 0 && <dl className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">{detailItems.map(([label, value]) => <div key={label} className="rounded-xl border border-divider bg-white p-3"><dt className="text-[11px] font-semibold text-slate-500">{label}</dt><dd className="mt-1 text-sm font-semibold text-slate-800">{value}</dd></div>)}</dl>}

      {/* Файл */}
      {files.length > 0 && (
        <section className="space-y-1 border-t border-divider pt-3">
          <p className="eyebrow">Хавсралт · {files.length}</p>
          <ul className="grid gap-2 sm:grid-cols-2">
            {files.map((file, i) => {
              const item = typeof file === 'string'
                ? { name: file, url: /^https?:\/\//i.test(file) ? file : '' }
                : file
              return (
                <li key={item.id || i}><AttachmentPreview file={item} index={i} onPreview={onPreview} onDownload={onDownload} /></li>
              )
            })}
          </ul>
        </section>
      )}

      {/* Сэтгэгдлүүд */}
      {Array.isArray(request.comments) && request.comments.length > 0 && (
        <section className="space-y-1.5 border-t border-divider pt-3">
          <p className="eyebrow">Сэтгэгдэл · {request.comments.length}</p>
          <ul className="space-y-1.5">
            {request.comments.map((c, i) => (
              <li key={i} className="flex items-start gap-2 rounded-lg bg-slate-50 px-3 py-2 text-sm">
                <Ico name="chat" className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <span className="text-slate-700">{c}</span>
              </li>
            ))}
          </ul>
        </section>
      )}

      {/* Удирдлагын үйлдэл */}
      {canAct && (
        <fieldset disabled={action.busy} aria-busy={action.busy} className="space-y-3 rounded-xl border border-info/20 bg-info/5 p-3.5 sm:p-4">
          <div><h4 className="text-sm font-bold text-slate-800">Хүсэлтийг шийдвэрлэх</h4><p className="mt-0.5 text-xs text-slate-500">{jobsEnabled ? 'Зөвшөөрөхөд сонгосон ажилтанд холбогдсон ажил үүснэ. Тэр ажилтан хүлээн авсны дараа гүйцэтгэнэ.' : 'Хүсэлтийг зөвшөөрөх эсвэл татгалзаж шийдвэрлэнэ.'}</p></div>
          {jobsEnabled && <Field label="Ажлыг хариуцах ажилтан" required>
            <select
              className="input bg-white"
              value={assignedTo}
              onChange={(event) => setAssignedTo(event.target.value)}
              required
            >
              <option value="">Ажилтан сонгох</option>
              {eligibleUsers.map((user) => (
                <option key={user.id} value={user.id}>
                  {userName(user)}{user.dept ? ` · ${user.dept}` : ''}
                </option>
              ))}
            </select>
            {eligibleUsers.length === 0 && <p className="mt-1 text-xs text-danger">Ажилтан эсвэл туслахын эрхтэй хэрэглэгч бүртгэгдээгүй байна.</p>}
          </Field>}
          <textarea
            aria-label="Хүсэлтийн сэтгэгдэл"
            className="input min-h-20 bg-white text-sm"
            placeholder="Сэтгэгдэл бичих (заавал биш)…"
            value={note?.[request.id] || ''}
            onChange={(e) => setNote((n) => ({ ...n, [request.id]: e.target.value }))}
            rows={2}
          />
          <div className="flex flex-wrap justify-end gap-2">
            <button
              type="button"
              className="btn min-w-32"
              disabled={jobsEnabled && (!assignedTo || eligibleUsers.length === 0)}
              onClick={() => action.run(() => onApprove({
                ...request,
                jobDescription: details.description,
                dueDate: details.dueDate,
              }, assignedTo))}
            >
              <Ico name="check" />
              Зөвшөөрөх
            </button>
            <button
              type="button"
              className="btn-ghost min-w-32 border-danger/25 text-danger hover:border-danger/40 hover:bg-danger/5"
              onClick={() => action.run(() => onReject(request))}
            >
              Татгалзах
            </button>
            {note?.[request.id]?.trim() && (
              <button
                type="button"
                className="btn-ghost"
                onClick={() => action.run(() => onComment(request))}
              >
                <Ico name="chat" />
                Сэтгэгдэл үлдээх
              </button>
            )}
          </div>
          {action.busy && <p role="status" className="text-xs text-brand">Хүсэлтийг боловсруулж байна…</p>}
          {action.error && <p role="alert" className="text-sm text-danger">{action.error}</p>}
        </fieldset>
      )}
    </article>
  )
}

/* ─────────────────────────────────────────────
   RequestBoard
   ───────────────────────────────────────────── */
export default function RequestBoard({ me, users = [], departments = [], requests = [], canSend, actions, jobsEnabled = true }) {
  const [form, setForm] = useState(EMPTY_FORM)
  const [modalOpen, setModalOpen] = useState(false)
  const [sending, setSending] = useState(false)
  const [sendError, setSendError] = useState('')
  const [note, setNote] = useState({})
  const [search, setSearch] = useState('')
  const [stateFilter, setStateFilter] = useState('all')
  const [page, setPage] = useState(1)

  const isDir = me.role === 'director' || me.apiRole === 'ADMIN'

  /* Миний харах хүсэлтүүд */
  const list = useMemo(
    () => (isDir ? requests : requests.filter((r) => String(r.from) === String(me.id))),
    [requests, isDir, me.id],
  )

  /* Фильтр тоо */
  const counts = useMemo(() => {
    const c = { all: list.length, pending: 0, approved: 0, rejected: 0 }
    for (const r of list) c[pickState(r)]++
    return c
  }, [list])

  /* Шүүлт */
  const visibleRequests = useMemo(() => {
    const q = search.trim().toLowerCase()
    return list.filter((r) => {
      if (stateFilter !== 'all' && pickState(r) !== stateFilter) return false
      if (!q) return true
      const text = `${r.requestCode || ''} ${r.title || ''} ${r.desc || ''} ${r.departmentName || ''}`.toLowerCase()
      return text.includes(q)
    })
  }, [list, search, stateFilter])

  /* Pagination */
  const pageCount = Math.max(1, Math.ceil(visibleRequests.length / PAGE_SIZE))
  useEffect(() => { setPage(1) }, [search, stateFilter])
  useEffect(() => { setPage((p) => Math.min(p, pageCount)) }, [pageCount])
  const pageRequests = visibleRequests.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE)

  const hasFilter = !!search || stateFilter !== 'all'

  /* ── Илгээх ──────────────────────────────────── */
  const send = async () => {
    if (sending || !form.title.trim()) return

    const details = [
      form.requestType && `Хүсэлтийн төрөл: ${form.requestType}`,
      `Яаралтай байдал: ${form.urgency}`,
      form.location && `Байршил: ${form.location}`,
      form.dueDate && `Хүссэн гүйцэтгэх огноо: ${form.dueDate}`,
      form.phone && `Холбоо барих утас: ${form.phone}`,
    ].filter(Boolean).join('\n')

    const description = [form.desc.trim(), details].filter(Boolean).join('\n\n')
    if (description.length > 2000) { setSendError('Тайлбар болон нэмэлт мэдээлэл нийлээд 2000 тэмдэгтээс хэтрэхгүй байна. Тайлбараа товчилно уу.'); return }

    setSending(true)
    setSendError('')
    try {
      const ok = await actions.send({
        ...form,
        desc: description,
        departmentId: form.departmentId ? Number(form.departmentId) : null,
      })
      if (ok !== false) {
        setForm(EMPTY_FORM)
        setModalOpen(false)
      } else setSendError('Хүсэлт илгээгдсэнгүй. Холболтоо шалгаад дахин оролдоно уу.')
    } catch (error) {
      setSendError(error?.message || 'Хүсэлт илгээхэд алдаа гарлаа.')
    } finally {
      setSending(false)
    }
  }

  /* ── Сэтгэгдэл ──────────────────────────────── */
  const addComment = async (r) => {
    const comment = String(note[r.id] || '').trim()
    if (!comment) return
    const ok = await actions.comment(r.id, comment)
    if (ok !== false) setNote((n) => ({ ...n, [r.id]: '' }))
  }

  const approve = (r, assignedTo) => actions.approve(r, assignedTo)
  const reject  = (r) => actions.reject(r.id)
  const download = (file) => actions.download?.(file)
  const preview = (file) => actions.preview?.(file)

  const closeModal = useCallback(() => {
    if (sending) return
    setModalOpen(false)
  }, [sending])

  return (
    <div className="space-y-4">
      {/* ── Толгой: Шинэ хүсэлт товчлуур ──────── */}
      {canSend && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-blue-200 bg-gradient-to-r from-blue-50 via-white to-white px-4 py-3.5 shadow-sm sm:px-5">
          <div className="flex items-center gap-3">
            <span aria-hidden className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-white text-brand shadow-sm ring-1 ring-blue-100">
              <Ico name="plus" className="h-5 w-5" />
            </span>
            <div className="min-w-0">
              <p className="text-sm font-semibold leading-5 text-ink">Хүсэлт бүртгүүлэх</p>
              <p className="text-xs text-slate-500">Шинэ хүсэлт үүсгэж, хяналтад оруулна.</p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => { setSendError(''); setModalOpen(true) }}
            className="btn shrink-0"
          >
            <Ico name="plus" />
            Шинэ хүсэлт
          </button>
        </div>
      )}

      {/* ── Хайлт + шүүлт ────────────────────── */}
      {list.length > 0 && (
        <section className="card space-y-3">
          <div className="relative">
            <span aria-hidden className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400">
              <Ico name="search" />
            </span>
            <input
              type="search"
              className="input has-leading-icon"
              placeholder="Код, нэр, тайлбараар хайх…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              aria-label="Хүсэлт хайх"
            />
            {search && (
              <button
                type="button"
                onClick={() => setSearch('')}
                aria-label="Хайлтыг цэвэрлэх"
                className="absolute right-2.5 top-1/2 grid h-7 w-7 -translate-y-1/2 place-items-center rounded-full text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-600 focus-visible:ring-2 focus-visible:ring-brand/40"
              >
                <Ico name="close" className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          <div
            role="group"
            aria-label="Төлөвөөр шүүх"
            className="flex gap-1 overflow-x-auto rounded-xl border border-divider bg-slate-50 p-1"
          >
            {FILTERS.map(({ value, label }) => {
              const active = stateFilter === value
              return (
                <button
                  key={value}
                  type="button"
                  aria-pressed={active}
                  onClick={() => setStateFilter(value)}
                  className={`flex min-h-9 shrink-0 items-center gap-1.5 rounded-lg px-3 text-xs font-semibold outline-none transition-colors focus-visible:ring-2 focus-visible:ring-brand/40 ${
                    active ? 'bg-white text-brand shadow-sm' : 'text-slate-600 hover:bg-white/70'
                  }`}
                >
                  {label}
                  <span className={`tabular-nums ${active ? 'text-brand' : 'text-slate-400'}`}>
                    {counts[value]}
                  </span>
                </button>
              )
            })}
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500">
            <p className="tabular-nums">
              {visibleRequests.length} / {list.length} хүсэлт харагдаж байна
            </p>
            {hasFilter && (
              <button
                type="button"
                onClick={() => { setSearch(''); setStateFilter('all') }}
                className="font-semibold text-brand underline-offset-2 hover:underline focus-visible:underline"
              >
                Шүүлтийг цэвэрлэх
              </button>
            )}
          </div>
        </section>
      )}

      {/* ── Хоосон төлөв ─────────────────────── */}
      {list.length === 0 && (
        <div className="card flex flex-col items-center gap-2 py-12 text-center">
          <span aria-hidden className="grid h-14 w-14 place-items-center rounded-2xl bg-slate-50 text-slate-400">
            <Ico name="inbox" className="h-6 w-6" />
          </span>
          <p className="font-medium text-slate-700">Хүсэлт байхгүй</p>
          <p className="text-sm text-slate-500">Шинэ хүсэлт үүсгэхэд энд харагдана.</p>
          {canSend && (
            <button
              type="button"
              onClick={() => { setSendError(''); setModalOpen(true) }}
              className="btn mt-2"
            >
              <Ico name="plus" />
              Шинэ хүсэлт үүсгэх
            </button>
          )}
        </div>
      )}

      {list.length > 0 && visibleRequests.length === 0 && (
        <div className="card flex flex-col items-center gap-2 py-10 text-center">
          <span aria-hidden className="grid h-12 w-12 place-items-center rounded-2xl bg-slate-50 text-slate-400">
            <Ico name="search" className="h-5 w-5" />
          </span>
          <p className="font-medium text-slate-700">Хайлтад тохирох хүсэлт олдсонгүй</p>
          <p className="text-sm text-slate-500">Хайлтын үг эсвэл шүүлтээ өөрчлөөд үзээрэй.</p>
          <button
            type="button"
            onClick={() => { setSearch(''); setStateFilter('all') }}
            className="btn-ghost btn-sm mt-1"
          >
            Шүүлтийг цэвэрлэх
          </button>
        </div>
      )}

      {/* ── Жагсаалт ─────────────────────────── */}
      {pageRequests.length > 0 && (
        <ul className="space-y-3">
          {pageRequests.map((r) => (
            <li key={r.id}>
              <RequestCard
                request={r}
                  jobsEnabled={jobsEnabled}
                users={users}
                isDir={isDir}
                note={note}
                setNote={setNote}
                onComment={addComment}
                onApprove={approve}
                onReject={reject}
                onDownload={download}
                onPreview={preview}
                onLoadFiles={actions.filesForRequest}
              />
            </li>
          ))}
        </ul>
      )}

      {/* ── Pagination ───────────────────────── */}
      {visibleRequests.length > PAGE_SIZE && (
        <nav aria-label="Хуудаслалт" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-divider bg-white px-3 py-2.5 shadow-sm">
          <span className="text-xs tabular-nums text-slate-500">
            {(page - 1) * PAGE_SIZE + 1}–{Math.min(page * PAGE_SIZE, visibleRequests.length)} / {visibleRequests.length} хүсэлт
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              className="btn-ghost btn-sm"
              disabled={page <= 1}
              onClick={() => setPage((p) => Math.max(1, p - 1))}
              aria-label="Өмнөх хуудас"
            >
              <Ico name="arrowLeft" className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Өмнөх</span>
            </button>
            <span className="min-w-14 text-center text-xs font-medium tabular-nums text-slate-600">
              {page} / {pageCount}
            </span>
            <button
              type="button"
              className="btn-ghost btn-sm"
              disabled={page >= pageCount}
              onClick={() => setPage((p) => Math.min(pageCount, p + 1))}
              aria-label="Дараах хуудас"
            >
              <span className="hidden sm:inline">Дараах</span>
              <Ico name="arrowRight" className="h-3.5 w-3.5" />
            </button>
          </div>
        </nav>
      )}

      {/* ── Modal ────────────────────────────── */}
      {canSend && (
        <Modal
          open={modalOpen}
          onClose={closeModal}
          title="Шинэ хүсэлт бүртгүүлэх"
          size="md"
        >
          <RequestForm
            form={form}
            setForm={setForm}
            onSubmit={send}
            onCancel={closeModal}
            sending={sending}
            error={sendError}
            departments={departments}
          />
        </Modal>
      )}

      <style>{`
        @keyframes modal-in {
          from { opacity: 0; }
          to   { opacity: 1; }
        }
        @keyframes panel-in {
          from { opacity: 0; transform: translateY(12px) scale(.98); }
          to   { opacity: 1; transform: translateY(0) scale(1); }
        }
        @media (prefers-reduced-motion: reduce) {
          *[class*="animate-"], [style*="modal-in"], [style*="panel-in"] {
            animation: none !important;
          }
        }
      `}</style>
    </div>
  )
}
