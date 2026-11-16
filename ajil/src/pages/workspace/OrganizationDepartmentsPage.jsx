import { useEffect, useState } from 'react'
import { api } from '../../services/apiClient.js'
import { Field } from '../../components/ui/index.jsx'

const empty = { code: '', name: '', description: '', isActive: true, managerUserId: '', managerName: '', managerTitle: '' }

export default function OrganizationDepartmentsPage({ workspace, canManage, embedded = false, initialCreate = false }) {
  const [departments, setDepartments] = useState([])
  const [members, setMembers] = useState([])
  const [form, setForm] = useState(initialCreate ? { ...empty } : null)
  const [editingId, setEditingId] = useState(null)
  const [loading, setLoading] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [search, setSearch] = useState('')
  const [reload, setReload] = useState(0)
  const workspaceId = workspace?.id
  const isOrganization = ['ORGANIZATION', 'CLUB'].includes(workspace?.type)

  useEffect(() => {
    let active = true
    if (!workspaceId || !isOrganization) return
    setLoading(true)
    setError('')
    Promise.allSettled([api.organizationDepartments(workspaceId), canManage ? api.departmentManagers(workspaceId) : Promise.resolve([])]).then(([items, people]) => {
      if (items.status === 'rejected') throw items.reason
      if (active) { setDepartments(items.value); setMembers(people.status === 'fulfilled' ? people.value : []); setError('') }
    }).catch(e => { if (active) setError(e.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [workspaceId, isOrganization, canManage, reload])

  if (!workspaceId || !isOrganization) return <div className="card text-sm text-slate-500">Хэлтэс удирдахын тулд байгууллага сонгоно уу.</div>

  const change = (key, value) => setForm(current => ({ ...current, [key]: value }))
  const start = item => { setEditingId(item?.id ?? null); setForm(item ? { ...empty, ...item, description: item.description || '', managerUserId: item.managerUserId ?? '', managerName: item.managerName || '', managerTitle: item.managerTitle || '' } : { ...empty }); setError(''); setSuccess('') }
  const save = async event => {
    event.preventDefault()
    if (!canManage || busy || loading || !form.code.trim() || !form.name.trim()) return
    setBusy(true); setError(''); setSuccess('')
    try {
      const body = { code: form.code.trim().toUpperCase(), name: form.name.trim(), description: form.description.trim(), isActive: form.isActive, managerUserId: form.managerUserId ? Number(form.managerUserId) : null, managerName: form.managerName.trim() || null, managerTitle: form.managerTitle.trim() || null }
      const saved = editingId
        ? await api.updateOrganizationDepartment(workspaceId, editingId, body)
        : await api.createOrganizationDepartment(workspaceId, body)
      const expectedTitle = body.managerTitle || 'Хэлтсийн удирдлага'
      const receivedTitle = String(saved.managerTitle || '').trim() || 'Хэлтсийн удирдлага'
      if (receivedTitle !== expectedTitle || (body.managerName || '') !== String(saved.managerName || '').trim() && !body.managerUserId) {
        throw new Error('Удирдлагын гарчиг эсвэл нэр хадгалагдсангүй. Холбогдсон backend-ийг V31/V32 өөрчлөлттэй шинэ JAR-аар шинэчилнэ үү. Бусад талбар хадгалагдсан байж болно.')
      }
      setDepartments(items => [...items.filter(item => item.id !== saved.id), saved].sort((a, b) => a.name.localeCompare(b.name)))
      setSuccess(editingId ? 'Хэлтсийн мэдээлэл хадгаллаа.' : 'Хэлтэс үүсгэлээ.')
      setForm(null); setEditingId(null)
      window.dispatchEvent(new Event('member-employment-updated'))
    } catch (e) { setError(e.message || 'Хэлтэс хадгалахад алдаа гарлаа.') }
    finally { setBusy(false) }
  }
  const remove = async item => {
    if (!canManage || busy || !window.confirm(`“${item.name}” хэлтсийг устгах уу?`)) return
    setBusy(true); setError(''); setSuccess('')
    try {
      await api.deleteOrganizationDepartment(workspaceId, item.id)
      setDepartments(items => items.filter(value => value.id !== item.id))
      if (editingId === item.id) { setForm(null); setEditingId(null) }
      setSuccess('Хэлтэс устгалаа.')
      window.dispatchEvent(new Event('member-employment-updated'))
    } catch (e) { setError(e.message || 'Хэлтэс устгахад алдаа гарлаа.') }
    finally { setBusy(false) }
  }
  const needle = search.trim().toLowerCase()
  const filtered = departments.filter(item => [item.code, item.name, item.managerName, item.managerTitle, item.description].filter(Boolean).join(' ').toLowerCase().includes(needle))

  return <section className="space-y-4">
    <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
      <div className="min-w-0">{embedded && <h2 className="break-words text-lg font-semibold text-ink">Харьяа хэлтсүүд</h2>}<p className="mt-1 text-sm leading-5 text-slate-500">Нийт {departments.length} хэлтэс · Удирдлагын нэрийг гараар оруулах эсвэл гишүүдээс сонгоно.</p></div>
      {canManage && <button type="button" className="btn w-full shrink-0 sm:w-auto" disabled={busy || loading} onClick={() => start(null)}>＋ Хэлтэс үүсгэх</button>}
    </div>
    {error && <div role="alert" className="page-message is-error"><p>{error}</p>{!form && <button type="button" className="btn-ghost" disabled={busy || loading} onClick={() => setReload(value => value + 1)}>Дахин ачаалах</button>}</div>}
    {success && <p role="status" className="rounded-xl bg-green-50 px-4 py-3 text-sm text-green-700">{success}</p>}
    {canManage && form && <form className="card space-y-4" onSubmit={save}>
      <h3 className="font-semibold text-ink">{editingId ? 'Хэлтэс засах' : 'Шинэ хэлтэс'}</h3>
      <fieldset disabled={busy || loading} className="grid gap-3 sm:grid-cols-2">
        <Field label="Хэлтсийн код" required><input className="input uppercase" required maxLength={50} placeholder="HR" value={form.code} onChange={e => change('code', e.target.value)} /></Field>
        <Field label="Хэлтсийн нэр" required><input className="input" required maxLength={150} placeholder="Хүний нөөц" value={form.name} onChange={e => change('name', e.target.value)} /></Field>
        <Field label="Удирдлагын гарчиг" hint="Карт дээрх “Хэлтсийн удирдлага” гэсэн бичвэрийг өөрчилнө. Хоосон бол үндсэн гарчиг харагдана.">
          <input className="input" maxLength={100} placeholder="Жишээ: Захирал, Хэлтсийн дарга" value={form.managerTitle} onChange={e => change('managerTitle', e.target.value)} />
        </Field>
        <Field label="Удирдлагын овог, нэр" className="rounded-xl border border-blue-200 bg-blue-50 p-4 sm:col-span-2" hint="Удирдлагын нэрийг гараар бичиж, өөрчилж болно. Хоосон бол удирдлага томилоогүй гэж харагдана.">
          <input className="input" maxLength={150} placeholder="Удирдлагын овог, нэр" value={form.managerName} onChange={e => setForm(current => ({ ...current, managerName: e.target.value, managerUserId: '' }))} />
        </Field>
        <Field label="Бүртгэлтэй гишүүнээс сонгох" hint="Сонголтоор. Сонгосон гишүүний нэрийг автоматаар оруулна.">
          <select className="input" value={form.managerUserId} onChange={e => {
            const member = members.find(person => String(person.userId) === e.target.value)
            setForm(current => ({ ...current, managerUserId: e.target.value, managerName: member ? member.fullName || member.email || '' : current.managerName }))
          }}>
            <option value="">Гараар оруулах</option>
            {form.managerUserId && !members.some(member => String(member.userId) === String(form.managerUserId)) && <option value={form.managerUserId} disabled>{form.managerName || 'Өмнөх удирдлага'} · идэвхтэй гишүүн биш</option>}
            {members.map(member => <option key={member.userId} value={member.userId}>{member.fullName || member.email}{member.fullName && member.email ? ` · ${member.email}` : ''}</option>)}
          </select>
        </Field>
        <Field label="Тайлбар" className="sm:col-span-2"><textarea className="input" rows={3} maxLength={2000} value={form.description} onChange={e => change('description', e.target.value)} /></Field>
        <Field label="Төлөв"><select className="input" value={String(form.isActive)} onChange={e => change('isActive', e.target.value === 'true')}><option value="true">Идэвхтэй</option><option value="false">Идэвхгүй</option></select></Field>
      </fieldset>
      <div className="grid grid-cols-2 gap-2 sm:flex"><button className="btn w-full sm:w-auto" disabled={busy || loading || !form.code.trim() || !form.name.trim()}>{busy ? 'Хадгалж байна…' : 'Хадгалах'}</button><button type="button" className="btn-ghost w-full sm:w-auto" disabled={busy} onClick={() => { setForm(null); setEditingId(null) }}>Болих</button></div>
    </form>}
    <input className="input w-full sm:max-w-md" type="search" aria-label="Хэлтсийн код, нэр, удирдлага, тайлбараар хайх" placeholder="Код, нэр, удирдлагаар хайх…" value={search} onChange={e => setSearch(e.target.value)} />
    {loading ? <p role="status" className="page-message is-loading">Хэлтсүүдийг ачаалж байна…</p> : <ul className="grid gap-4 xl:grid-cols-2">
      {filtered.map(item => <li key={item.id} className="card space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 flex-1"><h3 className="break-words text-lg font-semibold text-ink">{item.name}</h3><div className="mt-2 flex flex-wrap items-center gap-2"><span className="rounded-md bg-slate-100 px-2 py-1 text-xs font-semibold text-slate-700">Код: {item.code}</span><span className={`rounded-full px-2.5 py-1 text-xs font-semibold ${item.isActive ? 'bg-green-50 text-green-800' : 'bg-slate-100 text-slate-700'}`}>{item.isActive ? 'Идэвхтэй' : 'Идэвхгүй'}</span></div></div>
          {canManage && <div className="grid grid-cols-2 gap-2 sm:flex sm:shrink-0"><button type="button" className="btn-ghost w-full sm:w-auto" disabled={busy} onClick={() => start(item)}>Засах</button><button type="button" className="btn-ghost w-full text-red-700 sm:w-auto" disabled={busy} onClick={() => remove(item)}>Устгах</button></div>}
        </div>
        <dl className="grid gap-4 sm:grid-cols-2">
          <div className={`min-w-0 rounded-xl border p-4 ${item.managerName ? 'border-blue-200 bg-blue-50' : 'border-amber-200 bg-amber-50'}`}><dt className={`text-sm font-semibold ${item.managerName ? 'text-blue-800' : 'text-amber-800'}`}>{item.managerTitle || 'Хэлтсийн удирдлага'}</dt><dd className="mt-1 break-words text-base font-bold text-ink">{item.managerName || 'Удирдлага томилоогүй'}</dd></div>
          {item.description && <div className="min-w-0 rounded-xl border border-slate-200 bg-slate-50 p-4"><dt className="text-sm font-semibold text-slate-700">Тайлбар</dt><dd className="mt-1 whitespace-pre-wrap break-words text-sm leading-6 text-slate-700">{item.description}</dd></div>}
        </dl>
      </li>)}
      {!filtered.length && !error && <li className="card py-8 text-center text-sm text-slate-500 xl:col-span-2">{needle ? 'Хайлтанд тохирох хэлтэс олдсонгүй.' : canManage ? 'Хэлтэс алга. “Хэлтэс үүсгэх” товчоор нэмнэ үү.' : 'Одоогоор хэлтэс бүртгэгдээгүй байна.'}{needle && <button type="button" className="block mx-auto mt-3 text-brand" onClick={() => setSearch('')}>Хайлтыг цэвэрлэх</button>}</li>}
    </ul>}
  </section>
}

