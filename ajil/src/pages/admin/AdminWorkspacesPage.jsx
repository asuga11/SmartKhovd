import { useEffect, useState } from 'react'
import UserAvatar from '../../components/ui/UserAvatar.jsx'
import { api } from '../../services/apiClient.js'
import { isPlatformAccount } from '../../utils/navigation.js'
import { WORKSPACE_FEATURES, toggleFeature } from '../../utils/workspaceFeatures.js'

const typeNames = { ORGANIZATION: 'Байгууллага', CLUB: 'Клуб' }
const moduleNames = { CORE: 'Үндсэн платформ', JOBS: 'Ажил', REQUESTS: 'Хүсэлт', DEPARTMENTS: 'Хэлтэс', MEMBERS: 'Гишүүд', REPORTS: 'Тайлан', MEETINGS: 'Хурал' }
const roleNames = { ORG_OWNER: 'Эзэмшигч', CLUB_OWNER: 'Эзэмшигч', ORG_ADMIN: 'Админ', CLUB_ADMIN: 'Админ', ORG_MEMBER: 'Гишүүн', CLUB_MEMBER: 'Гишүүн' }

export default function AdminWorkspacesPage({ me, onWorkspaceCreated, onWorkspaceDeleted }) {
  const allowed = isPlatformAccount(me)
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)
  const [name, setName] = useState('')
  const [type, setType] = useState('ORGANIZATION')
  const [slug, setSlug] = useState('')
  const [logo, setLogo] = useState(null)
  const [preview, setPreview] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState('')
  const [expanded, setExpanded] = useState(null)
  const [members, setMembers] = useState({})
  const [deleting, setDeleting] = useState(null)
  const [deleteError, setDeleteError] = useState('')
  const [success, setSuccess] = useState('')
  const [catalog, setCatalog] = useState([])
  const [catalogLoading, setCatalogLoading] = useState(true)
  const [catalogError, setCatalogError] = useState('')
  const [catalogVersion, setCatalogVersion] = useState(0)
  const [moduleCodes, setModuleCodes] = useState([...WORKSPACE_FEATURES])

  useEffect(() => {
    if (!allowed) return
    let active = true
    setCatalogLoading(true); setCatalogError('')
    api.platformModules().then(data => { if (active) setCatalog(data) })
      .catch(e => { if (active) setCatalogError(e.message || 'Сервисийн жагсаалтыг ачаалж чадсангүй.') })
      .finally(() => { if (active) setCatalogLoading(false) })
    return () => { active = false }
  }, [allowed, catalogVersion])

  useEffect(() => {
    if (!allowed) return
    let active = true
    setLoading(true); setError('')
    api.platformWorkspaces().then(data => { if (active) setItems(data) })
      .catch(e => { if (active) setError(e.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [allowed, version])

  useEffect(() => {
    if (!logo) { setPreview(''); return }
    const url = URL.createObjectURL(logo)
    setPreview(url)
    return () => URL.revokeObjectURL(url)
  }, [logo])

  const save = async event => {
    event.preventDefault()
    if (saving || !allowed || catalogLoading || catalogError) return
    if (!name.trim() || !logo) { setFormError('Нэр болон лого зураг оруулна уу.'); return }
    if (logo.size > 5 * 1024 * 1024) { setFormError('Лого зураг 5 MB-аас хэтрэхгүй байна.'); return }
    setSaving(true); setFormError('')
    try {
      const created = await api.createPlatformWorkspace({ name: name.trim(), type, slug: slug.trim() || undefined, parentTenantId: null, moduleCodes }, logo)
      setItems(current => [...current, created].sort((a, b) => a.name.localeCompare(b.name)))
      setName(''); setSlug(''); setLogo(null); setModuleCodes([...WORKSPACE_FEATURES]); setShowForm(false)
      onWorkspaceCreated?.(created)
    } catch (e) { setFormError(e.message || 'Бүртгэл үүсгэж чадсангүй.') }
    finally { setSaving(false) }
  }

  const remove = async item => {
    if (!allowed || deleting !== null) return
    if (!window.confirm(`“${item.name}” ${typeNames[item.type] === 'Клуб' ? 'клубийг' : 'байгууллагыг'} устгах уу?\nГишүүд энэ нэгжид хандах боломжгүй болно. Ажил, хүсэлт болон түүх хадгалагдана.`)) return
    setDeleting(item.id); setDeleteError(''); setSuccess('')
    try {
      await api.deletePlatformWorkspace(item.id)
      setItems(current => current.filter(workspace => workspace.id !== item.id))
      setExpanded(current => current === item.id ? null : current)
      setMembers(current => { const next = { ...current }; delete next[item.id]; return next })
      setSuccess(`“${item.name}”-г устгалаа.`)
      onWorkspaceDeleted?.(item)
    } catch (e) { setDeleteError(e.message || 'Устгахад алдаа гарлаа. Дахин оролдоно уу.') }
    finally { setDeleting(null) }
  }

  const loadMembers = async id => {
    if (!allowed) return
    setMembers(current => ({ ...current, [id]: { status: 'loading' } }))
    try {
      const [data, services] = await Promise.all([api.workspaceMembers(id), api.platformWorkspaceModules(id)])
      setMembers(current => ({ ...current, [id]: { status: 'ready', data, services } }))
    } catch (e) { setMembers(current => ({ ...current, [id]: { status: 'error', error: e.message } })) }
  }
  const toggleMembers = id => {
    setExpanded(current => current === id ? null : id)
    if (!members[id]) loadMembers(id)
  }

  const changeMeetingsSetting = async (id, enabled) => {
    const update = values => setMembers(current => ({ ...current, [id]: { ...current[id], ...values } }))
    update({ changingMeetings: true, meetingsError: '' })
    try {
      update({ services: await api.setWorkspaceMeetingsEnabled(id, enabled) })
    } catch (e) {
      update({ meetingsError: e.message })
    } finally {
      update({ changingMeetings: false })
    }
  }

  if (!allowed) return null
  return <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_340px]">
    <section className="space-y-3" aria-label="Байгууллага, клубын бүртгэл">
      {deleteError && <p role="alert" className="card text-sm text-red-700">{deleteError}</p>}
      {success && <p role="status" className="card text-sm text-green-700">{success}</p>}
      {error && <div role="alert" className="card text-sm text-red-700">{error}<button type="button" className="btn-ghost ml-2" onClick={() => setVersion(value => value + 1)}>Дахин ачаалах</button></div>}
      {loading ? <p role="status" className="card text-sm text-slate-500">Бүртгэлүүдийг ачаалж байна…</p> : !error && !items.length ? <p className="card text-sm text-slate-500">Одоогоор байгууллага, клуб бүртгэгдээгүй байна.</p> : items.map(item => <article key={item.id} className="card space-y-4">
        <div className="flex flex-wrap items-center gap-3">
          {item.logoUrl && <img src={item.logoUrl} alt={`${item.name} лого`} className="h-12 w-12 rounded-xl border border-divider object-contain p-1" />}
          <div className="min-w-0 flex-1"><h3 className="break-words font-semibold text-ink">{item.name}</h3><p className="text-sm text-slate-500">{typeNames[item.type] || item.type}</p></div>
          <button type="button" className="btn-ghost" aria-expanded={expanded === item.id} aria-controls={`members-${item.id}`} onClick={() => toggleMembers(item.id)}>{expanded === item.id ? 'Хаах' : 'Гишүүд'}</button>
          <button type="button" className="btn-ghost text-red-700" disabled={deleting !== null} aria-label={`${item.name}-г устгах`} aria-busy={deleting === item.id} onClick={() => remove(item)}>{deleting === item.id ? 'Устгаж байна…' : 'Устгах'}</button>
        </div>
        {expanded === item.id && <div id={`members-${item.id}`} className="border-t border-divider pt-4">
          {members[item.id]?.status === 'ready' && <section className="mb-4 space-y-2" aria-label={`${item.name}-ийн сервисүүд`}><h4 className="text-sm font-semibold">Ашиглах сервисүүд</h4><ul className="flex flex-wrap gap-2">{members[item.id].services.filter(service => service.status === 'ENABLED').map(service => <li key={service.code} className="badge badge-brand">{moduleNames[service.code] || service.name}</li>)}</ul></section>}
          {members[item.id]?.services?.filter(service => service.code === 'MEETINGS').map(service => <div key={service.code} className="mb-4 space-y-2">
            <button type="button" className="btn-ghost" disabled={members[item.id].changingMeetings}
              onClick={() => changeMeetingsSetting(item.id, service.status !== 'ENABLED')}>
              {service.status === 'ENABLED' ? 'Хурлын сервис хаах' : 'Хурлын сервис нээх'}
            </button>
            {members[item.id].meetingsError && <p role="alert" className="text-sm text-red-700">{members[item.id].meetingsError}</p>}
          </div>)}
          {members[item.id]?.status === 'loading' && <p role="status" className="text-sm text-slate-500">Гишүүдийг ачаалж байна…</p>}
          {members[item.id]?.status === 'error' && <div role="alert" className="text-sm text-red-700">{members[item.id].error}<button type="button" className="btn-ghost ml-2" onClick={() => loadMembers(item.id)}>Дахин ачаалах</button></div>}
          {members[item.id]?.status === 'ready' && <><p className="mb-3 text-xs text-slate-500">Нийт {members[item.id].data.length} идэвхтэй гишүүн</p><ul className="divide-y divide-divider">{members[item.id].data.map(member => <li key={member.userId} className="flex flex-wrap items-center gap-3 py-3"><UserAvatar u={member} size="sm" /><div className="min-w-0 flex-1"><p className="break-words text-sm font-medium">{member.fullName || member.email}</p><p className="break-words text-xs text-slate-500">{member.email}</p></div><span className="badge badge-brand">{roleNames[member.role] || member.role}</span></li>)}</ul></>}
        </div>}
      </article>)}
    </section>
    <section className="space-y-3" aria-label="Байгууллага, клуб үүсгэх">
      <button type="button" className="btn" disabled={saving} aria-expanded={showForm} aria-controls="create-workspace" onClick={() => { setShowForm(value => !value); setFormError('') }}>{showForm ? 'Болих' : 'Байгууллага, клуб нэмэх'}</button>
      {showForm && <form id="create-workspace" className="card space-y-4" onSubmit={save}>
        <h2 className="font-semibold text-ink">Шинэ бүртгэл</h2>
        <fieldset disabled={saving} className="space-y-4">
          <label className="block text-sm font-medium">Нэр<input className="input mt-1" value={name} onChange={event => setName(event.target.value)} maxLength={150} required /></label>
          <label className="block text-sm font-medium">Төрөл<select className="input mt-1" value={type} onChange={event => setType(event.target.value)}><option value="ORGANIZATION">Байгууллага</option><option value="CLUB">Клуб</option></select></label>
          <fieldset className="space-y-2" aria-describedby="workspace-services-help" disabled={catalogLoading || !!catalogError}>
            <legend className="mb-2 text-sm font-semibold">Ашиглах сервисүүд</legend>
            <p id="workspace-services-help" className="text-xs leading-5 text-slate-500">Сервис бүрийг тусад нь сонгоно. Нэгийг сонгох эсвэл хасахад бусад сонголт өөрчлөгдөхгүй.</p>
            {catalogLoading && <p role="status" className="text-sm text-slate-500">Сервисүүдийг ачаалж байна…</p>}
            {catalog.map(service => <label key={service.code} className="flex items-center gap-3 rounded-lg border border-divider px-3 py-2 text-sm"><input type="checkbox" checked={service.core || moduleCodes.includes(service.code)} disabled={service.core} onChange={event => setModuleCodes(current => toggleFeature(current, service.code, event.target.checked))} /><span className="flex-1">{moduleNames[service.code] || service.name}</span>{service.core && <span className="text-xs text-slate-500">Заавал</span>}</label>)}
          </fieldset>
          {catalogError && <div role="alert" className="text-sm text-red-700">{catalogError}<button type="button" className="btn-ghost mt-2" onClick={() => setCatalogVersion(value => value + 1)}>Сервисүүдийг дахин ачаалах</button></div>}
          <label className="block text-sm font-medium">Лого зураг<input className="input mt-1" type="file" accept="image/png,image/jpeg,image/webp,image/gif" onChange={event => setLogo(event.target.files?.[0] || null)} required /><span className="mt-1 block text-xs text-slate-500">PNG, JPEG, WebP, GIF · 5 MB хүртэл</span></label>
          {preview && <img src={preview} alt="Логоны урьдчилсан харагдац" className="h-20 w-20 rounded-xl border border-divider object-contain" />}
          <label className="block text-sm font-medium">Хаяг нэр (сонголтоор)<input className="input mt-1" value={slug} onChange={event => setSlug(event.target.value)} maxLength={80} placeholder="Автоматаар үүсгэнэ" /></label>
        </fieldset>
        {formError && <p role="alert" className="text-sm text-red-700">{formError}</p>}
        <button className="btn w-full" disabled={saving || catalogLoading || !!catalogError || !name.trim() || !logo} aria-busy={saving}>{saving ? 'Үүсгэж байна…' : 'Үүсгэх'}</button>
      </form>}
    </section>
  </div>
}
