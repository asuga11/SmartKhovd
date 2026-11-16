import { hasFeature } from '../../utils/workspaceFeatures.js'
import { useEffect, useMemo, useRef, useState } from 'react'
import { Field, Avatar, userName } from '../ui/index.jsx'
import { ROLES } from '../../utils/constants.js'
import { localDateInput } from '../../utils/dates.js'

/* ─── Туслах ────────────────────────────────────── */
const ROLE_OPTIONS = Object.entries(ROLES)

function normalize(str) {
  return String(str ?? '').toLowerCase().trim()
}

function userHaystack(user) {
  return [
    userName(user),
    user.phone,
    user.username,
    user.workspaceNames?.join(' '),
    user.email,
    user.departmentName,
    user.position,
  ]
    .filter(Boolean)
    .map(normalize)
    .join(' ')
}

function makeEmpty() {
  return {
    phone: '',
    password: '',
    role: 'worker',
    isActive: true,
    lastName: '',
    name: '',
    email: '',
    membershipExpiresAt: '',
    departmentId: '',
    position: '',
  }
}

/* ─── Дэд компонент: хайлтын талбар ─────────────── */
function SearchInput({ value, onChange, resultCount, total }) {
  return (
    <div className="relative">
      <span aria-hidden className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-4 w-4">
          <circle cx="11" cy="11" r="8" />
          <path d="m21 21-4.35-4.35" />
        </svg>
      </span>
      <input
        type="search"
        className="input has-leading-icon pr-20"
        placeholder="Нэр, утас, нэгж, албан тушаалаар хайх"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        aria-label="Хэрэглэгч хайх"
      />
      {value && (
        <button
          type="button"
          onClick={() => onChange('')}
          aria-label="Хайлтыг цэвэрлэх"
          className="absolute right-2 top-1/2 grid h-7 w-7 -translate-y-1/2 place-items-center rounded-full text-slate-400 outline-none transition-colors hover:bg-slate-100 hover:text-slate-600 focus-visible:ring-2 focus-visible:ring-brand/40"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="h-3.5 w-3.5" aria-hidden="true">
            <path d="m6 6 12 12M18 6 6 18" />
          </svg>
        </button>
      )}
      <span className={`pointer-events-none absolute ${value ? 'right-12' : 'right-3'} top-1/2 hidden -translate-y-1/2 text-xs tabular-nums text-slate-500 sm:block`}>
        {resultCount} / {total}
      </span>
    </div>
  )
}

/* ─── Дэд компонент: хоосон төлөв ───────────────── */
function EmptyState({ hasQuery, onClear }) {
  return (
    <div className="card flex flex-col items-center gap-2 py-10 text-center">
      <span aria-hidden className="grid h-12 w-12 place-items-center rounded-2xl bg-slate-50 text-slate-400">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-5 w-5">
          <path d="M16 19v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1" />
          <path d="M9.5 10a3 3 0 1 0 0-6 3 3 0 0 0 0 6" />
          <path d="M21 19v-1a4 4 0 0 0-3-3.8" />
        </svg>
      </span>
      <p className="text-sm font-medium text-slate-700">
        {hasQuery ? 'Хэрэглэгч олдсонгүй' : 'Хэрэглэгч байхгүй'}
      </p>
      <p className="text-xs text-slate-500">
        {hasQuery ? 'Хайлтын нөхцөлийг өөрчлөөд үзнэ үү.' : 'Дээрх формоос шинэ хэрэглэгч нэмнэ үү.'}
      </p>
      {hasQuery && (
        <button type="button" onClick={onClear} className="btn-ghost btn-sm mt-1">
          Хайлтыг цэвэрлэх
        </button>
      )}
    </div>
  )
}

/* ─── Дэд компонент: хэрэглэгчийн мөр ───────────── */
function UserRow({ u, onEdit, onDelete, showDepartments = true }) {
  return (
    <li className="card flex flex-wrap items-center gap-3 transition-colors hover:bg-slate-50/60">
      <Avatar u={u} />

      <div className="min-w-0 flex-1 text-sm">
        <div className="truncate font-medium text-ink">{userName(u)}</div>
        <div className="mt-0.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-slate-500">
          <span className="badge badge-brand">Албан тушаал: {String(u.position || '').trim() || 'Бүртгээгүй'}</span>
          {u.isActive === false && <span className="rounded-md bg-red-50 px-1.5 py-0.5 font-medium text-red-700">Идэвхгүй</span>}
          {u.phone && <span className="truncate">{u.phone}</span>}
          {u.email && <span className="truncate">{u.email}</span>}
          {u.membershipExpiresAt && <span>{u.membershipExpiresAt} хүртэл</span>}
          {showDepartments && u.departmentName && <span className="font-medium text-blue-700">{u.departmentName}</span>}
          {(u.workspaceNames || []).map(name => <span key={name} className="rounded-md bg-slate-100 px-1.5 py-0.5 text-slate-600">{name}</span>)}
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-2">
        {onEdit && <button
          type="button"
          onClick={() => onEdit(u)}
          className="btn-ghost btn-sm"
          aria-label={`${userName(u)}-г засах`}
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-3.5 w-3.5" aria-hidden="true">
            <path d="M12 20h9" />
            <path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4Z" />
          </svg>
          <span className="hidden sm:inline">Засах</span>
        </button>}
        {onDelete && (
          <button
            type="button"
            onClick={() => onDelete(u)}
            className="btn-ghost btn-sm text-danger hover:border-red-200 hover:bg-red-50"
            aria-label={`${userName(u)}-г устгах`}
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
    </li>
  )
}

/* ─── Гол компонент ─────────────────────────────── */
export default function UserTable({ users = [], onSave, onDelete, canManage: requestedManagement = false, allowEdit = true, allowCreate = true, platformMode = false, memberMode = false, workspace, departments = [], departmentsDisabled = false }) {
  const unit = workspace?.type === 'CLUB' ? 'клуб' : 'байгууллага'
  const unitFrom = workspace?.type === 'CLUB' ? 'клубээс' : 'байгууллагаас'
  const canManage = requestedManagement && !!onSave && (platformMode || !!workspace?.id)
  const formRef = useRef(null)

  const [form, setForm] = useState(() => makeEmpty())
  const [editing, setEditing] = useState(null)
  const [showForm, setShowForm] = useState(false)
  const [query, setQuery] = useState('')
  const [departmentFilter, setDepartmentFilter] = useState('')
  const [saving, setSaving] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [error, setError] = useState('')
  useEffect(() => {
    if (!showForm) return
    formRef.current?.scrollIntoView({ behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth', block: 'start' })
    formRef.current?.querySelector('input')?.focus({ preventScroll: true })
  }, [showForm, editing])

  const set = (k) => (e) => {
    setForm((prev) => ({ ...prev, [k]: e.target.value }))
    if (error) setError('')
  }

  const reset = () => {
    setForm(makeEmpty())
    setEditing(null)
    setShowForm(false)
    setError('')
  }

  const startCreate = () => {
    setForm(makeEmpty())
    setEditing(null)
    setError('')
    setShowForm(true)
  }

  const canSave =
    !!form.name?.trim() &&
    (platformMode && editing ? !!form.username?.trim() : !!form.phone?.trim()) &&
    (editing ? true : !!form.password?.trim()) &&
    (editing ? true : !!form.email?.trim()) &&
    !saving

  const save = async () => {
    if (!canSave) return
    setSaving(true)
    setError('')
    try {
      const ok = await onSave(editing, form)
      if (ok !== false) reset()
    } catch (e) {
      setError(e?.message || 'Хадгалахад алдаа гарлаа.')
    } finally {
      setSaving(false)
    }
  }

  const editUser = (u) => {
    setEditing(u.id)
    setShowForm(true)
    setForm({
      ...makeEmpty(),
      ...u,
      phone: platformMode ? u.phone || '' : u.phone || u.username || '',
      password: '',
    })
    setError('')
  }

  const confirmDelete = async (u) => {
    if (saving || deleting) return
    const message = platformMode ? `${userName(u)} хэрэглэгчийг устгах уу? Бүх байгууллага, клубийн гишүүнчлэл болон нэвтрэх эрх цуцлагдана. Ажил, түүхэн бүртгэл хадгалагдана.` : `${userName(u)} ${memberMode ? `гишүүнийг энэ ${unitFrom}` : 'хэрэглэгчийг энэ ERP-аас'} хасах уу? Энэ нь зөвхөн одоо сонгосон нэгжийн гишүүнчлэлд хамаарна.`
    if (!window.confirm(message)) return
    setDeleting(true); setError('')
    try { await onDelete(u.id) }
    catch (e) { setError(e.message || 'Хэрэглэгч устгахад алдаа гарлаа.') }
    finally { setDeleting(false) }
  }

  const groupByDepartment = memberMode && hasFeature(workspace?.moduleCodes, 'DEPARTMENTS')
  const departmentGroups = useMemo(() => {
    if (!groupByDepartment) return []
    const groups = new Map(departments.map(department => [String(department.id), { id: String(department.id), name: department.name, users: [] }]))
    groups.set('0', { id: '0', name: 'Хэлтэс оноогоогүй', users: [] })
    for (const user of users) {
      const id = user.departmentId == null ? '0' : String(user.departmentId)
      if (!groups.has(id)) groups.set(id, { id, name: user.departmentName || 'Хэлтсийн нэр тодорхойгүй', users: [] })
      groups.get(id).users.push(user)
    }
    return [...groups.values()].filter(group => group.id !== '0').sort((a, b) => a.name.localeCompare(b.name, 'mn')).concat(groups.get('0'))
  }, [groupByDepartment, departments, users])

  const visibleUsers = useMemo(() => {
    const q = normalize(query)
    return users.filter(u => (!q || userHaystack(u).includes(q)) &&
      (!groupByDepartment || !departmentFilter || String(u.departmentId ?? 0) === departmentFilter))
  }, [users, query, groupByDepartment, departmentFilter])
  const visibleIds = new Set(visibleUsers.map(user => user.id))
  const visibleGroups = departmentGroups.filter(group => !departmentFilter || group.id === departmentFilter)
    .map(group => ({ ...group, users: group.users.filter(user => visibleIds.has(user.id)) }))
    .filter(group => group.users.length > 0)

  const renderUser = u => <UserRow
    showDepartments={hasFeature(workspace?.moduleCodes, 'DEPARTMENTS')}
    key={u.id}
    u={u}
    onEdit={canManage && !saving && !deleting && allowEdit && (!platformMode || u.apiRole !== 'ADMIN' && u.role !== 'admin') && (!memberMode || !u.protectedMember) ? editUser : undefined}
    onDelete={canManage && !saving && !deleting && onDelete && (!platformMode || u.apiRole !== 'ADMIN' && u.role !== 'admin') && (!memberMode || !u.protectedMember) ? confirmDelete : undefined}
  />

  const isEditing = editing !== null

  return (
    <div className="space-y-3">
      <div className="flex justify-end">
        {canManage && allowCreate && !showForm && (
          <button type="button" className="btn" onClick={startCreate}>
            <span aria-hidden="true">＋</span>
            {memberMode ? 'Гишүүн нэмэх' : 'Хэрэглэгч нэмэх'}
          </button>
        )}
      </div>
      {!showForm && error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">{error}</p>}
      {/* ── Форм ──────────────────────────────────── */}
      {showForm && <form
        ref={formRef}
        onSubmit={(e) => { e.preventDefault(); save() }}
        className="card space-y-4 border-divider bg-gradient-to-br from-white to-blue-50/40"
      >
        <div className="border-b border-divider pb-3">
          <h2 className="font-semibold text-ink">
            {isEditing ? `${memberMode ? 'Гишүүний' : 'Хэрэглэгчийн'} мэдээлэл засах` : memberMode ? 'Гишүүн нэмэх' : 'Хэрэглэгч нэмэх'}
          </h2>
          <p className="mt-1 text-sm text-slate-500">
            {memberMode ? `Өөрийн ${unit === 'клуб' ? 'клубийн' : 'байгууллагын'} гишүүний мэдээлэл, эрх болон гишүүнчлэлийг тохируулна.` : 'Хэрэглэгчийн мэдээлэл болон нэгжийн гишүүнчлэлийг тохируулна.'}
          </p>
        </div>

        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Овог" htmlFor="u-lastName">
            <input id="u-lastName" className="input" autoComplete="family-name" value={form.lastName} onChange={set('lastName')} />
          </Field>

          <Field label="Нэр" htmlFor="u-name" required>
            <input id="u-name" className="input" autoComplete="given-name" value={form.name} onChange={set('name')} required />
          </Field>

          {platformMode && isEditing && <Field label="Нэвтрэх нэр" htmlFor="u-username" required>
            <input id="u-username" className="input" autoComplete="username" maxLength={100} value={form.username || ''} onChange={set('username')} required />
          </Field>}
          <Field label={platformMode && isEditing ? 'Утас' : 'Нэвтрэх нэр / утас'} htmlFor="u-phone" required={!platformMode || !isEditing}>
            <input id="u-phone" className="input" autoComplete="tel" inputMode="tel" maxLength={platformMode && isEditing ? 30 : undefined} value={form.phone} onChange={set('phone')} required={!platformMode || !isEditing} />
          </Field>

          <Field label="E-mail" htmlFor="u-email" required={!isEditing}>
            <input id="u-email" className="input" type="email" autoComplete="email" maxLength={150} required={!isEditing} value={form.email} onChange={set('email')} />
          </Field>

          <Field label="Нууц үг" htmlFor="u-password" required={!isEditing} hint={isEditing ? 'Хоосон орхивол өөрчлөгдөхгүй.' : undefined}>
            <input
              id="u-password"
              className="input"
              type="password"
              minLength={8}
              maxLength={72}
              autoComplete="new-password"
              value={form.password}
              onChange={set('password')}
              required={!isEditing}
            />
          </Field>

          <Field label={memberMode ? `Энэ ${unit === 'клуб' ? 'клубийн' : 'байгууллагын'} ажлын эрх` : 'Бүртгэлийн үндсэн эрх'} htmlFor="u-role">
            <select id="u-role" className="input" value={form.role} onChange={set('role')}>
              {ROLE_OPTIONS.filter(([key]) => key !== 'admin').map(([k, v]) => (
                <option key={k} value={k}>{v}</option>
              ))}
            </select>
          </Field>

          {memberMode && hasFeature(workspace?.moduleCodes, 'DEPARTMENTS') && ['ORGANIZATION', 'CLUB'].includes(workspace?.type) && <Field label="Харьяа хэлтэс" hint="Ажилтны харьяалах хэлтсийг сонгоно.">
            <select className="input" value={form.departmentId || ''} onChange={set('departmentId')} disabled={departmentsDisabled}>
              <option value="">Хэлтэс сонгоогүй</option>
              {departmentsDisabled && form.departmentId && !departments.some(item => String(item.id) === String(form.departmentId)) && <option value={form.departmentId}>{form.departmentName || 'Одоогийн хэлтэс'}</option>}
              {departments.map(department => <option key={department.id} value={department.id} disabled={!department.isActive && String(department.id) !== String(form.departmentId)}>{department.name}{department.isActive ? '' : ' · Идэвхгүй'}</option>)}
            </select>
          </Field>}
          {memberMode && <Field label="Албан тушаал">
            <input className="input" maxLength={150} placeholder="Жишээ: Нягтлан бодогч" value={form.position || ''} onChange={set('position')} />
          </Field>}

          {isEditing && <Field label="Төлөв" htmlFor="u-active">
            <label className="flex h-[42px] items-center gap-2 rounded-lg border border-divider px-3 text-sm text-slate-700">
              <input
                id="u-active"
                type="checkbox"
                checked={form.isActive !== false}
                onChange={(e) => setForm(current => ({ ...current, isActive: e.target.checked }))}
              />
              {memberMode ? 'Энэ байгууллагад идэвхтэй' : 'Идэвхтэй хэрэглэгч'}
            </label>
          </Field>}
          {memberMode && <Field label="Гишүүнчлэл дуусах огноо" hint="Хоосон бол хугацаагүй.">
            <input type="date" min={isEditing ? undefined : localDateInput()} className="input" value={form.membershipExpiresAt || ''} onChange={set('membershipExpiresAt')} />
          </Field>}
        </div>

        {error && (
          <div role="alert" aria-live="assertive" className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-3.5 py-3 text-sm text-red-700">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true">
              <circle cx="12" cy="12" r="10" />
              <path d="M12 8v4M12 16h.01" />
            </svg>
            <span>{error}</span>
          </div>
        )}

        <div className="flex flex-wrap gap-2 border-t border-divider pt-4">
          <button type="submit" className="btn" disabled={!canSave} aria-busy={saving}>
            {saving && (
              <svg className="h-4 w-4 animate-spin" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                <circle cx="12" cy="12" r="10" stroke="currentColor" strokeOpacity=".25" strokeWidth="4" />
                <path d="M22 12a10 10 0 0 0-10-10" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
              </svg>
            )}
            {saving ? 'Хадгалж байна…' : isEditing ? 'Өөрчлөлт хадгалах' : memberMode ? 'Гишүүн үүсгэх' : 'Хэрэглэгч үүсгэх'}
          </button>
          <button type="button" className="btn-ghost" disabled={saving} onClick={reset}>
            Болих
          </button>
        </div>
      </form>}

      {/* ── Хайлт ─────────────────────────────────── */}
      <SearchInput
        value={query}
        onChange={setQuery}
        resultCount={visibleUsers.length}
        total={users.length}
      />
      {groupByDepartment && <label className="block max-w-md text-sm font-medium text-slate-700">Хэлтсээр шүүх
        <select className="input mt-1" value={departmentFilter} onChange={event => setDepartmentFilter(event.target.value)}>
          <option value="">Бүх хэлтэс · {users.length} гишүүн</option>
          {departmentGroups.map(group => <option key={group.id} value={group.id}>{group.name} · {group.users.length} гишүүн</option>)}
        </select>
      </label>}

      {/* ── Жагсаалт ──────────────────────────────── */}
      {visibleUsers.length === 0 ? (
        <EmptyState hasQuery={!!query.trim() || !!departmentFilter} onClear={() => { setQuery(''); setDepartmentFilter('') }} />
      ) : groupByDepartment ? (
        <div className="space-y-4">
          {visibleGroups.map(group => <section key={group.id} aria-label={`${group.name} гишүүд`} className="overflow-hidden rounded-xl border border-divider bg-white">
            <div className="flex items-center justify-between gap-3 border-b border-divider bg-slate-50 px-4 py-3">
              <h2 className="font-semibold text-ink">{group.name}</h2>
              <span className="text-sm text-slate-500">{group.users.length} гишүүн</span>
            </div>
            <ul className="record-list">{group.users.map(renderUser)}</ul>
          </section>)}
        </div>
      ) : (
        <ul className="record-list">
          {visibleUsers.map(renderUser)}
        </ul>
      )}
    </div>
  )
}
