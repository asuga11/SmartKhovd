import { useEffect, useState } from 'react'
import UserTable from '../../components/users/UserTable.jsx'
import { api } from '../../services/apiClient.js'
import { hasFeature } from '../../utils/workspaceFeatures.js'
import { canUseMembersPage } from '../../utils/navigation.js'

export default function MembersPage({ workspaceId, workspace, me }) {
  const canManage = String(workspace?.id) === String(workspaceId) && canUseMembersPage(me, workspace)
  const unitFrom = workspace?.type === 'CLUB' ? 'клубээс' : 'байгууллагаас'
  const [members, setMembers] = useState([])
  const [departments, setDepartments] = useState([])
  const [loading, setLoading] = useState(false)
  const [busy, setBusy] = useState(false)
  const [loaded, setLoaded] = useState(false)
  const [loadError, setLoadError] = useState('')
  const [departmentError, setDepartmentError] = useState('')
  const [reload, setReload] = useState(0)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const load = async () => { setMembers(await api.memberProfiles(workspaceId)) }

  useEffect(() => {
    let active = true
    if (!workspaceId || !canManage) return
    setLoading(true)
    setLoadError('')
    setDepartmentError('')
    Promise.allSettled([api.memberProfiles(workspaceId), hasFeature(workspace?.moduleCodes, 'DEPARTMENTS') && ['ORGANIZATION', 'CLUB'].includes(workspace?.type) ? api.organizationDepartments(workspaceId) : Promise.resolve([])]).then(([profiles, departmentList]) => {
      if (!active) return
      if (profiles.status === 'rejected') throw profiles.reason
      setMembers(profiles.value); setLoaded(true)
      setDepartments(departmentList.status === 'fulfilled' ? departmentList.value : [])
      if (departmentList.status === 'rejected') setDepartmentError('Хэлтсийн жагсаалт ачаалсангүй. Гишүүдээ удирдаж болно; хэлтэс өөрчлөхийн өмнө дахин ачаална уу.')
    })
      .catch(e => { if (active) setLoadError(e.message || 'Гишүүдийг ачаалж чадсангүй.') })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [workspaceId, canManage, workspace?.type, workspace?.moduleCodes, reload])

  if (!workspaceId) return <p className="card text-sm text-slate-500">Байгууллага эсвэл клуб сонгоно уу.</p>
  if (!canManage) return <p className="card text-sm text-slate-500">Энэ байгууллага, клубийн гишүүдийг удирдах эрхгүй байна.</p>

  const save = async (id, form) => {
    if (busy) return false
    setBusy(true)
    try {
      setError(''); setSuccess('')
      const fullName = [form.lastName, form.name].map(value => String(value || '').trim()).filter(Boolean).join(' ')
      const previous = members.find(member => String(member.id) === String(id))
      const body = {
        fullName, username: form.phone.trim(), phone: form.phone.trim(), email: form.email.trim(),
        password: form.password || undefined, role: previous && previous.role === form.role ? previous.apiRole : form.role.toUpperCase(),
        isActive: form.isActive !== false, membershipExpiresAt: form.membershipExpiresAt || null,
        departmentId: form.departmentId ? Number(form.departmentId) : null, position: (form.position || '').trim(),
      }
      if (id) {
        await api.updateMemberProfile(workspaceId, id, body)
      } else {
        await api.createWorkspaceMember(workspaceId, {
          fullName, username: body.username, phone: body.phone, email: body.email,
          password: body.password, platformRole: body.role, expiresAt: body.membershipExpiresAt,
          departmentId: body.departmentId, position: body.position,
        })
      }
      window.dispatchEvent(new Event('member-employment-updated'))
      setSuccess(id ? 'Гишүүний мэдээлэл хадгаллаа.' : 'Гишүүн үүсгэлээ. Нэвтрэх нэр / утас болон нууц үгээрээ нэвтэрнэ.')
      try {
        await load()
        setLoadError('')
      } catch {
        setLoadError('Мэдээлэл хадгалагдсан. Жагсаалтыг шинэчилж чадсангүй; дахин ачаална уу.')
      }
      return true
    } finally { setBusy(false) }
  }
  const remove = async id => {
    if (busy) return
    setBusy(true)
    setError(''); setSuccess('')
    try {
      await api.removeWorkspaceMember(workspaceId, id)
      setMembers(items => items.filter(member => member.id !== id))
      setSuccess(`Гишүүнийг ${unitFrom} хаслаа.`)
    } catch (e) { setError(e.message || 'Гишүүнийг хасаж чадсангүй.') }
    finally { setBusy(false) }
  }

  return <div className="space-y-4">
    <p className="text-sm text-slate-500">{workspace?.name} · Нийт {members.length} гишүүн</p>
    {error && <p role="alert" className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}
    {success && <p role="status" className="rounded-xl bg-green-50 px-4 py-3 text-sm text-green-700">{success}</p>}
    {loadError && <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"><p>{loadError}</p><button type="button" className="btn-ghost" disabled={loading || busy} onClick={() => setReload(value => value + 1)}>Дахин ачаалах</button></div>}
    {departmentError && <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"><p>{departmentError}</p><button type="button" className="btn-ghost" disabled={loading || busy} onClick={() => setReload(value => value + 1)}>Дахин ачаалах</button></div>}
    {loading ? <p role="status" className="text-sm text-slate-500">Гишүүдийг ачаалж байна…</p>
      : loaded && <fieldset disabled={busy || !!loadError} className="min-w-0"><UserTable users={members} onSave={save} onDelete={remove} canManage memberMode workspace={workspace} departments={departments} departmentsDisabled={!!departmentError} /></fieldset>}
  </div>
}
