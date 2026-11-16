import { useMemo, useRef, useState } from 'react'
import { Button, Field } from '../ui/index.jsx'
import { localDateInput } from '../../utils/dates.js'
import { ATTACHMENT_ACCEPT, ATTACHMENT_HINT } from '../../utils/attachments.js'
import AssigneeSelect from './AssigneeSelect.jsx'
import MultiAssigneeSelect, { assignmentRecipients } from './MultiAssigneeSelect.jsx'

/* ─── Тогтмолууд ─────────────────────────────────── */
const EMPTY_FORM = {
  title: '',
  desc: '',
  departmentId: '',
  assignedTo: '',
  assignmentMode: 'single',
  assignedUserIds: [],
  assignedDepartmentIds: [],
  isPublic: false,
  requestId: '',
  dueDate: '',
  files: [],
}

const MAX_TITLE = 200
const MAX_DESC = 2000

/* ─── Туслах ────────────────────────────────────── */
function formatFileSize(bytes) {
  if (!bytes) return ''
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

/* ─── Дэд: толгой ───────────────────────────────── */
function FormHeader() {
  return (
    <div className="border-b border-divider pb-4">
      <p className="mt-1 text-sm text-slate-500">
        Ажлын мэдээлэл, хариуцах ажилтан болон хугацааг оруулна уу.
      </p>
    </div>
  )
}

/* ─── Дэд: файлын жагсаалт ──────────────────────── */
function FilePreview({ files }) {
  if (!files.length) return null

  return (
    <ul className="mt-2 space-y-1.5">
      {files.map((file, i) => (
        <li
          key={`${file.name}-${i}`}
          className="flex items-center gap-2 rounded-lg border border-divider bg-slate-50/70 px-2.5 py-1.5 text-xs"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true">
            <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
            <path d="M14 2v6h6" />
          </svg>
          <span className="truncate text-slate-700" title={file.name}>{file.name}</span>
          {file.size && <span className="ml-auto shrink-0 text-slate-400">{formatFileSize(file.size)}</span>}
        </li>
      ))}
    </ul>
  )
}

/* ─── Гол компонент ────────────────────────────── */
export default function JobForm({
  departments = [],
  users = [],
  assignmentDepartments = [],
  requests = [],
  onSave,
  onCancel,
  onManageCategories,
}) {
  const firstDept = departments[0]?.id || ''
  const [form, setForm] = useState({ ...EMPTY_FORM, departmentId: firstDept })
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const fileInputRef = useRef(null)

  /* ── Setter ─────────────────────────────────── */
  const set = (k) => (e) => {
    setForm((prev) => ({ ...prev, [k]: e.target.value }))
    if (error) setError('')
  }

  const setFiles = (e) => {
    const files = Array.from(e.target.files || [])
    setForm((prev) => ({ ...prev, files }))
  }

  const clearFiles = () => {
    setForm((prev) => ({ ...prev, files: [] }))
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  /* ── Validation ─────────────────────────────── */
  const validation = useMemo(() => {
    const errors = []
    if (!form.title.trim()) errors.push('Ажлын нэр шаардлагатай.')
    if (form.assignmentMode === 'multiple') {
      const count = assignmentRecipients(users, form.assignedUserIds, form.assignedDepartmentIds).length
      if (!count) errors.push('Хариуцах хэлтэс эсвэл гишүүдээ сонгоно уу.')
      if (count > 500) errors.push('Нэг удаад 500 хүртэл гишүүнд ажил хариуцуулна.')
      if (form.requestId) errors.push('Бөөнөөр хариуцуулахад хүсэлтийн холбоосыг арилгана уу.')
    } else if (form.isPublic && !form.assignedTo) errors.push('Бүх нийтийн ажилд нэг хариуцагч сонгоно уу.')
    if (form.title.length > MAX_TITLE) errors.push(`Нэр ${MAX_TITLE} тэмдэгтээс хэтрэхгүй.`)
    if (form.desc.length > MAX_DESC) errors.push(`Тайлбар ${MAX_DESC} тэмдэгтээс хэтрэхгүй.`)
    if (form.dueDate) {
      const d = new Date(`${form.dueDate}T00:00:00`)
      const today = new Date()
      today.setHours(0, 0, 0, 0)
      if (!isNaN(d) && d < today) errors.push('Хугацаа өнгөрсөн огноо байна.')
    }
    return { errors, valid: errors.length === 0 }
  }, [form, users])

  const canSubmit = validation.valid && !saving

  /* ── Submit ─────────────────────────────────── */
  const submit = async (e) => {
    e?.preventDefault()
    if (!canSubmit) return

    setSaving(true)
    setError('')
    try {
      const payload = {
        ...form,
        title: form.title.trim(),
        desc: form.desc.trim(),
        departmentId: form.departmentId ? Number(form.departmentId) : null,
        assignedTo: form.assignedTo ? Number(form.assignedTo) : null,
        assignedUserIds: form.assignmentMode === 'multiple' ? form.assignedUserIds.map(Number) : [],
        assignedDepartmentIds: form.assignmentMode === 'multiple' ? form.assignedDepartmentIds.map(Number) : [],
        requestId: form.requestId ? Number(form.requestId) : null,
        dueDate: form.dueDate || null,
      }
      const ok = await onSave(payload)
      if (ok === false || ok === null) setError('Ажил үүсгэсэнгүй. Холболтоо шалгаад дахин оролдоно уу.')
    } catch (err) {
      setError(err?.message || 'Ажил үүсгэхэд алдаа гарлаа.')
    } finally {
      setSaving(false)
    }
  }

  const reset = () => {
    setForm({ ...EMPTY_FORM, departmentId: firstDept })
    setError('')
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  /* ── Render ─────────────────────────────────── */
  const activeRequests = requests.filter((r) => !r.rejected)

  return (
    <form onSubmit={submit} noValidate className="card w-full min-w-0 space-y-4">
      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.6fr)_minmax(280px,1fr)]">
        <section className="min-w-0 space-y-4" aria-label="Ажлын үндсэн мэдээлэл">
          <FormHeader />
          <Field label="Ажлын нэр" required hint={`${form.title.length} / ${MAX_TITLE}`}>
            <input className="input" value={form.title} onChange={set('title')} maxLength={MAX_TITLE} placeholder="Жишээ: Байгууллагын засварын ажил" autoFocus required />
          </Field>
          <Field label="Дэлгэрэнгүй тайлбар">
            <textarea className="input min-h-28" value={form.desc} onChange={set('desc')} maxLength={MAX_DESC} placeholder="Гүйцэтгэх ажил, хүлээгдэж буй үр дүн…" rows={4} />
          </Field>
      {/* ── Файл ───────────────────────────────── */}
      <Field
        label="Файл хавсаргах"
        hint={ATTACHMENT_HINT}
      >
        <input
          ref={fileInputRef}
          type="file"
          accept={ATTACHMENT_ACCEPT}
          className="input"
          multiple
          onChange={setFiles}
        />

        {form.files.length > 0 && (
          <div className="mt-2">
            <div className="flex items-center justify-between text-xs text-slate-500">
              <span>{form.files.length} файл сонгосон</span>
              <button
                type="button"
                onClick={clearFiles}
                className="text-slate-500 hover:text-danger focus-visible:underline"
              >
                Бүгдийг цэвэрлэх
              </button>
            </div>
            <FilePreview files={form.files} />
          </div>
        )}
      </Field>

        </section>
        <aside className="min-w-0 space-y-4 rounded-xl border border-divider bg-slate-50/70 p-4" aria-label="Ажлын тохиргоо">
          <h3 className="text-sm font-semibold text-ink">Хариуцлага, хугацаа</h3>
      {/* ── Ажлын ангилал ───────────────────────── */}
      <Field label="Ажлын ангилал" hint="Сонголтоор">
        <select className="input" value={form.departmentId} onChange={set('departmentId')}>
          <option value="">Ангилал сонгохгүй</option>
          {departments.map((dept) => (
            <option key={dept.id} value={dept.id}>
              {dept.name}
            </option>
          ))}
        </select>
        {onManageCategories && (
          <button
            type="button"
            className="mt-2 text-sm font-medium text-brand hover:underline"
            onClick={onManageCategories}
          >
            Ангилал нэмэх
          </button>
        )}
      </Field>

      {/* ── Ажилтан + хугацаа ──────────────────── */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-1">
        <Field label="Хариуцуулах хэлбэр">
          <select className="input" value={form.assignmentMode} disabled={saving} onChange={event => setForm(previous => ({ ...previous, assignmentMode: event.target.value, requestId: '', assignedTo: '' }))}>
            <option value="single">Нэг гишүүнд</option>
            <option value="multiple">Хэлтэс / олон гишүүнд</option>
          </select>
        </Field>
        {form.assignmentMode === 'multiple' ? <MultiAssigneeSelect
          users={users} departments={assignmentDepartments} selectedUserIds={form.assignedUserIds} selectedDepartmentIds={form.assignedDepartmentIds}
          onUsersChange={ids => setForm(previous => ({ ...previous, assignedUserIds: ids }))}
          onDepartmentsChange={ids => setForm(previous => ({ ...previous, assignedDepartmentIds: ids }))} disabled={saving}
        /> :
        <div className="space-y-2">
          <h4 className="text-sm font-medium text-slate-700">Хариуцах гишүүн</h4>
          <p className="text-xs text-slate-500">Өөрийн байгууллагын идэвхтэй гишүүдээс сонгоно.</p>
          <AssigneeSelect users={users} value={form.assignedTo} onChange={set('assignedTo')} required={form.isPublic} disabled={saving} />
          {!users.length && <p className="mt-1 text-xs text-slate-500">Идэвхтэй гишүүн алга. Гишүүд хэсгээс гишүүн нэмнэ үү.</p>}
        </div>}

        <div className="rounded-xl border border-divider bg-white p-3">
          <label className="flex items-center gap-2 text-sm font-semibold text-ink"><input type="checkbox" checked={form.isPublic} disabled={saving} onChange={event => setForm(previous => ({ ...previous, isPublic: event.target.checked }))} />Бүх нийтийн ажил</label>
          <p className="mt-2 text-xs leading-5 text-slate-500">{form.assignmentMode === 'multiple' ? 'Гишүүн бүрийн ажил байгууллагын бүх гишүүнд харагдана.' : 'Нэг ажилтан хариуцна.'} Байгууллагын бүх гишүүн харж, сэтгэгдэл бичиж, файл хавсаргана.</p>
        </div>

        <Field label="Дуусгах хугацаа">
          <input
            className="input"
            type="date"
            value={form.dueDate}
            onChange={set('dueDate')}
            min={localDateInput()}
          />
        </Field>
      </div>

      {/* ── Хүсэлт ─────────────────────────────── */}
      {activeRequests.length > 0 && form.assignmentMode === 'single' && (
        <Field label="Холбоотой хүсэлт" hint="Сонголтоор">
          <select className="input" value={form.requestId} onChange={set('requestId')}>
            <option value="">Хүсэлттэй холбохгүй</option>
            {activeRequests.map((r) => (
              <option key={r.id} value={r.id}>
                #{r.id} · {r.title || 'Хүсэлт'}
              </option>
            ))}
          </select>
        </Field>
      )}

        </aside>
      </div>
      {/* ── Алдаа ──────────────────────────────── */}
      {error && (
        <div role="alert" aria-live="assertive" className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-3.5 py-3 text-sm text-red-700">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true">
            <circle cx="12" cy="12" r="10" />
            <path d="M12 8v4M12 16h.01" />
          </svg>
          <span>{error}</span>
        </div>
      )}

      {/* ── Validation summary ─────────────────── */}
      {!validation.valid && form.title && validation.errors.length > 0 && (
        <ul className="space-y-1 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-3 text-xs text-amber-800">
          {validation.errors.map((msg) => (
            <li key={msg} className="flex items-start gap-1.5">
              <span aria-hidden className="mt-0.5">•</span>
              <span>{msg}</span>
            </li>
          ))}
        </ul>
      )}

      {/* ── Үйлдэл ─────────────────────────────── */}
      <div className="flex flex-wrap gap-2 border-t border-divider pt-4">
        <Button type="submit" disabled={!canSubmit} aria-busy={saving}>
          {saving && (
            <svg className="h-4 w-4 animate-spin" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <circle cx="12" cy="12" r="10" stroke="currentColor" strokeOpacity=".25" strokeWidth="4" />
              <path d="M22 12a10 10 0 0 0-10-10" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
            </svg>
          )}
          {saving ? 'Үүсгэж байна…' : 'Ажил үүсгэх'}
        </Button>

        {onCancel && (
          <Button type="button" variant="secondary" disabled={saving} onClick={onCancel}>
            Болих
          </Button>
        )}

        {(form.title || form.desc || form.files.length > 0) && onCancel && (
          <button
            type="button"
            onClick={reset}
            disabled={saving}
            className="ml-auto text-xs text-slate-500 hover:text-danger focus-visible:underline"
          >
            Формыг цэвэрлэх
          </button>
        )}
      </div>
    </form>
  )
}

