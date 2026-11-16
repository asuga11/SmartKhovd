import { useRef, useState } from 'react'
import { Field } from '../../components/ui/index.jsx'

/* ─── Тогтмолууд ─────────────────────────────────── */
const EMPTY_DEPARTMENT = { code: '', name: '', description: '', isActive: true }

/* ─── Туслах ────────────────────────────────────── */
/* ─── Дэд: жагсаалтын хоосон төлөв ──────────────── */
function EmptyList({ message, hint }) {
  return (
    <div className="card flex flex-col items-center gap-2 py-10 text-center">
      <span aria-hidden className="grid h-12 w-12 place-items-center rounded-2xl bg-slate-50 text-slate-400">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-5 w-5">
          <path d="M3 7h18M3 12h18M3 17h18" />
        </svg>
      </span>
      <p className="text-sm font-medium text-slate-700">{message}</p>
      {hint && <p className="text-xs text-slate-500">{hint}</p>}
    </div>
  )
}

/* ─── Дэд: мөрийн үйлдлийн товчлуур ─────────────── */
function RowActions({ onEdit, onDelete, label, disabled }) {
  return (
    <div className="flex shrink-0 items-center gap-1.5">
      {onEdit && <button type="button" disabled={disabled} onClick={onEdit} className="btn-ghost btn-sm" aria-label={`${label}-г засах`}>
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-3.5 w-3.5" aria-hidden="true">
          <path d="M12 20h9" />
          <path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4Z" />
        </svg>
        <span className="hidden sm:inline">Засах</span>
      </button>}
      {onDelete && (
        <button
          type="button"
          disabled={disabled}
          onClick={onDelete}
          className="btn-ghost btn-sm text-danger hover:border-red-200 hover:bg-red-50"
          aria-label={`${label}-г устгах`}
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-3.5 w-3.5" aria-hidden="true">
            <path d="M3 6h18" />
            <path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2" />
            <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6" />
          </svg>
          <span className="hidden sm:inline">Устгах</span>
        </button>
      )}
    </div>
  )
}

/* ─── Дэд: ангиллын форм ────────────────────────── */
function DepartmentForm({ value, onChange, onSubmit, onCancel, editing, saving, error }) {
  const canSubmit = value.code.trim() && value.name.trim() && !saving
  const formRef = useRef(null)

  return (
    <form
      ref={formRef}
      onSubmit={(e) => { e.preventDefault(); onSubmit() }}
      className="card space-y-4"
    >
      <div className="border-b border-divider pb-3">
        <h2 className="font-semibold text-ink">{editing ? 'Ангилал засах' : 'Ангилал нэмэх'}</h2>
        <p className="mt-1 text-sm text-slate-500">Байгууллагын/клубын ангиллын код, нэр болон төлөвийг тохируулна.</p>
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Ангиллын код" required>
          <input
            className="input font-mono uppercase"
            value={value.code}
            onChange={(e) => onChange({ ...value, code: e.target.value.toUpperCase() })}
            placeholder="Жишээ: HR-01"
            autoComplete="off"
            spellCheck={false}
            required
          />
        </Field>

        <Field label="Ангиллын нэр" required>
          <input
            className="input"
            value={value.name}
            onChange={(e) => onChange({ ...value, name: e.target.value })}
            placeholder="Хүний нөөцийн алба"
            required
          />
        </Field>

        <div className="sm:col-span-2">
          <Field label="Тайлбар">
            <input
              className="input"
              value={value.description}
              onChange={(e) => onChange({ ...value, description: e.target.value })}
              placeholder="Нэмэлт тайлбар (сонголтоор)"
            />
          </Field>
        </div>

        <Field label="Төлөв">
          <select
            className="input"
            value={String(value.isActive)}
            onChange={(e) => onChange({ ...value, isActive: e.target.value === 'true' })}
          >
            <option value="true">Идэвхтэй</option>
            <option value="false">Идэвхгүй</option>
          </select>
        </Field>
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-700">
          {error}
        </div>
      )}

      <div className="flex flex-wrap gap-2 border-t border-divider pt-4">
        <button type="submit" className="btn" disabled={!canSubmit} aria-busy={saving}>
          {saving && (
            <svg className="h-4 w-4 animate-spin" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <circle cx="12" cy="12" r="10" stroke="currentColor" strokeOpacity=".25" strokeWidth="4" />
              <path d="M22 12a10 10 0 0 0-10-10" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
            </svg>
          )}
          {saving ? 'Хадгалж байна…' : editing ? 'Өөрчлөлт хадгалах' : 'Ангилал нэмэх'}
        </button>
        <button type="button" className="btn-ghost" disabled={saving} onClick={onCancel}>
          Болих
        </button>
      </div>
    </form>
  )
}

/* ─── Дэд: ангиллын жагсаалт ────────────────────── */
function DepartmentList({ items, editingId, canEdit, canDelete, onEdit, onDelete, busy }) {
  if (!items.length) {
    return (
      <EmptyList
        message="Ангилал алга байна"
        hint={canEdit ? 'Дээрх формоос ангилал нэмнэ үү.' : undefined}
      />
    )
  }

  return (
    <ul className="record-list">
      {items.map((item) => {
        const editing = editingId === item.id
        return (
          <li
            key={item.id}
            className={`card flex flex-wrap items-center gap-3 transition-colors ${
              editing ? 'border-brand bg-blue-50/40 ring-1 ring-brand/20' : ''
            }`}
          >
            <div className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-brand-soft font-mono text-[10px] font-bold text-brand">
              {item.code?.slice(0, 5) || '—'}
            </div>

            <div className="min-w-0 flex-1">
              <div className="flex items-center gap-2">
                <span className="truncate font-medium text-ink">{item.name}</span>
                {editing && (
                  <span className="badge badge-brand shrink-0">Засаж байна</span>
                )}
              </div>
              <div className="mt-0.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-slate-500">
                <span className="font-mono">{item.code}</span>
                <span aria-hidden className="text-slate-300">·</span>
                <span className={`inline-flex items-center gap-1 ${item.isActive ? 'text-success' : 'text-slate-400'}`}>
                  <span aria-hidden className={`h-1.5 w-1.5 rounded-full ${item.isActive ? 'bg-success' : 'bg-slate-300'}`} />
                  {item.isActive ? 'Идэвхтэй' : 'Идэвхгүй'}
                </span>
                {item.description && (
                  <>
                    <span aria-hidden className="text-slate-300">·</span>
                    <span className="truncate">{item.description}</span>
                  </>
                )}
              </div>
            </div>

            <RowActions
              disabled={busy}
              label={item.name}
              onEdit={canEdit ? () => onEdit(item) : undefined}
              onDelete={canDelete ? () => onDelete(item) : undefined}
            />
          </li>
        )
      })}
    </ul>
  )
}

/* ─── Гол компонент ─────────────────────────────── */
export function WorkCategoriesPage({ departments = [], canEdit, canDelete, onSaveDepartment, onDeleteDepartment }) {
  const [department, setDepartment] = useState(EMPTY_DEPARTMENT)
  const [editDepartment, setEditDepartment] = useState(null)
  const [showDepartmentForm, setShowDepartmentForm] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')


  /* ── Хадгалах ───────────────────────────────── */
  const saveDepartment = async () => {
    if (saving) return
    setSaving(true)
    setError('')
    try {
      const payload = {
        ...department,
        code: department.code.trim().toUpperCase(),
        name: department.name.trim(),
        description: department.description.trim(),
      }
      const ok = await onSaveDepartment(editDepartment, payload)
      if (ok !== false) {
        setDepartment(EMPTY_DEPARTMENT)
        setEditDepartment(null)
        setShowDepartmentForm(false)
      }
    } catch (e) {
      setError(e?.message || 'Хадгалахад алдаа гарлаа.')
    } finally {
      setSaving(false)
    }
  }

  /* ── Устгах ─────────────────────────────────── */
  const removeDepartment = async (item) => {
    if (saving) return
    if (!window.confirm(`"${item.name}" ангиллыг устгах уу?`)) return
    setSaving(true)
    setError('')
    try {
      const ok = await onDeleteDepartment(item.id)
      if (ok === false) { setError('Ангиллыг устгасангүй. Дахин оролдоно уу.'); return }
      if (editDepartment === item.id) { setEditDepartment(null); setDepartment(EMPTY_DEPARTMENT); setShowDepartmentForm(false) }
    } catch (error) { setError(error?.message || 'Ангилал устгахад алдаа гарлаа.') }
    finally { setSaving(false) }
  }

  /* ── Edit handler-ууд ───────────────────────── */
  const startEditDepartment = (item) => {
    setEditDepartment(item.id)
    setShowDepartmentForm(true)
    setDepartment({ ...EMPTY_DEPARTMENT, ...item })
    setError('')
  }

  const cancelDepartment = () => {
    setEditDepartment(null)
    setDepartment(EMPTY_DEPARTMENT)
    setShowDepartmentForm(false)
    setError('')
  }

  return (
    <section className="space-y-4">
      <div>
        <p className="mt-1 text-sm text-slate-500">Ажил, хүсэлтийн дотоод ангиллыг удирдана.</p>
      </div>
      {canEdit && <>
        {!showDepartmentForm && (
          <div className="flex justify-end">
            <button type="button" className="btn" disabled={saving} onClick={() => { setDepartment(EMPTY_DEPARTMENT); setEditDepartment(null); setError(''); setShowDepartmentForm(true) }}>
              <span aria-hidden="true">＋</span>
              Ангилал нэмэх
            </button>
          </div>
        )}
        {showDepartmentForm && <DepartmentForm
          value={department}
          onChange={setDepartment}
          onSubmit={saveDepartment}
          onCancel={cancelDepartment}
          editing={!!editDepartment}
          saving={saving}
          error={error}
        />}
      </>}
      {error && !showDepartmentForm && <p role="alert" className="page-message is-error">{error}</p>}
      <DepartmentList
          busy={saving}
          items={departments}
          editingId={editDepartment}
          canEdit={canEdit}
          canDelete={canDelete}
          onEdit={startEditDepartment}
          onDelete={removeDepartment}
      />
    </section>
  )
}
