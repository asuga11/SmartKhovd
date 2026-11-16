import { useEffect, useState } from 'react'
import { api } from '../../services/apiClient.js'
import { workspaceService } from '../../services/workspaceService.js'
import { navFor } from '../../utils/navigation.js'
import { parseRoute } from '../../utils/routes.js'
import AppLayout from '../../components/layout/AppLayout.jsx'
import UserTable from '../../components/users/UserTable.jsx'
import ProfileCard from '../../components/profile/ProfileCard.jsx'
import AdminWorkspacesPage from './AdminWorkspacesPage.jsx'
import { Stat, Icon } from '../../components/ui/index.jsx'

const pages = {
  'admin-home': ['Хяналтын самбар', 'Платформын байгууллага, клуб болон хэрэглэгчдийн нэгдсэн тойм.'],
  'admin-workspaces': ['Байгууллага, клуб', 'Байгууллага, клуб үүсгэх, гишүүдийг харах, устгах.'],
  'admin-users': ['Хэрэглэгчид', 'Хэрэглэгч нэмэх, мэдээллийг засах, устгах.'],
  'admin-profile': ['Админ профайл', 'Платформын администраторын мэдээлэл.'],
}

export default function AdminApp({ me, onLogout }) {
  const [tab, setTab] = useState(() => parseRoute(location.hash).tab)
  const [workspaces, setWorkspaces] = useState([])
  const [summary, setSummary] = useState(null)
  const [workspaceId, setWorkspaceId] = useState('')
  const [users, setUsers] = useState([])
  const [loading, setLoading] = useState(true)
  const [usersLoading, setUsersLoading] = useState(false)
  const [usersWorkspaceId, setUsersWorkspaceId] = useState(null)
  const [error, setError] = useState('')
  const [usersError, setUsersError] = useState('')
  const [version, setVersion] = useState(0)
  const [usersVersion, setUsersVersion] = useState(0)
  const [usersSuccess, setUsersSuccess] = useState('')
  const [usersSaving, setUsersSaving] = useState(false)
  const createUser = async (id, form) => {
    if (!id && !workspaceId) throw new Error('Хэрэглэгч нэмэх байгууллага, клубээ сонгоно уу.')
    setUsersSaving(true); setUsersSuccess('')
    try {
      const previous = users.find(user => String(user.id) === String(id))
      const body = {
        username: id ? form.username.trim() : form.phone.trim(), phone: form.phone.trim(),
        fullName: [form.lastName, form.name].map(value => value.trim()).filter(Boolean).join(' '),
        email: form.email.trim(), password: form.password || undefined,
        role: previous && previous.role === form.role ? previous.apiRole : form.role.toUpperCase(),
        isActive: form.isActive !== false,
      }
      if (id) await api.updatePlatformUser(id, body)
      else await api.createPlatformUser(workspaceId, { ...body, workspaceIds: [Number(workspaceId)] })
      setUsersSuccess(id ? 'Хэрэглэгчийн мэдээлэл хадгаллаа.' : 'Хэрэглэгч үүсгэлээ. Нэвтрэх нэр болон нууц үгээрээ ERP хэсэгт нэвтэрнэ.')
      setUsersVersion(value => value + 1)
      setVersion(value => value + 1)
    } finally { setUsersSaving(false) }
  }
  const deleteUser = async id => {
    setUsersSaving(true); setUsersSuccess('')
    try {
      await api.deletePlatformUser(id)
      setUsers(items => items.filter(user => String(user.id) !== String(id)))
      setUsersSuccess('Хэрэглэгчийг устгаж, бүх нэгжийн гишүүнчлэл болон нэвтрэх эрхийг цуцаллаа.')
      setVersion(value => value + 1)
    } finally { setUsersSaving(false) }
  }
  const go = key => { location.hash = key.replace('admin-', 'admin/'); setTab(key) }

  useEffect(() => {
    const sync = () => {
      const route = parseRoute(location.hash)
      if (!pages[route.tab]) { location.hash = 'admin/home'; setTab('admin-home') }
      else setTab(route.tab)
    }
    sync()
    window.addEventListener('hashchange', sync)
    workspaceService.setActiveId(null)
    return () => { window.removeEventListener('hashchange', sync); workspaceService.setActiveId(null) }
  }, [])

  useEffect(() => {
    let active = true
    setLoading(true); setError('')
    Promise.all([api.platformOverview(), api.platformWorkspaces()]).then(([counts, items]) => {
      if (active) { setSummary(counts); setWorkspaces(items) }
    }).catch(e => { if (active) setError(e.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [version])

  useEffect(() => {
    if (tab !== 'admin-users') return
    let active = true
    setUsers([]); setUsersError(''); setUsersWorkspaceId(null); setUsersLoading(true)
    api.platformUsers(workspaceId || null).then(items => {
      if (active) { setUsers(items); setUsersWorkspaceId(workspaceId) }
    }).catch(e => { if (active) setUsersError(e.message) })
      .finally(() => { if (active) setUsersLoading(false) })
    return () => { active = false }
  }, [tab, workspaceId, usersVersion])

  const [title, sub] = pages[tab] || pages['admin-home']
  return <AppLayout me={me} nav={navFor('admin')} tab={tab} go={go} title={title} sub={sub} onLogout={onLogout}>
    {error && <div role="alert" className="mb-4 rounded-xl bg-red-50 p-4 text-sm text-red-700">{error}<button type="button" className="btn-ghost ml-3" onClick={() => setVersion(value => value + 1)}>Дахин ачаалах</button></div>}
    {tab === 'admin-home' && <section className="space-y-5">
      <div className="grid gap-4 sm:grid-cols-3">{[['Байгууллага', summary?.organizations, 'primary', 'catalog'], ['Клуб', summary?.clubs, 'blue', 'home'], ['ERP бүртгэл', summary?.accounts, 'teal', 'users']].map(([label, count, tone, icon]) => <Stat key={label} label={label} value={count ?? '—'} tone={tone} icon={icon} loading={loading} sub="Платформын нийт бүртгэл" />)}</div>
      <div className="card space-y-3"><h2 className="font-semibold text-ink">Байгууллага, клубын бүртгэл</h2><p className="text-sm leading-6 text-slate-600">Админ шинэ байгууллага, клуб үүсгэж, бүртгэлтэй нэгж болон хэрэглэгчдийн мэдээллийг харна.</p><button type="button" className="btn" onClick={() => go('admin-workspaces')}><Icon n="plus" size="sm" />Байгууллага, клуб үүсгэх</button></div>
    </section>}
    {tab === 'admin-workspaces' && <AdminWorkspacesPage me={me} onWorkspaceCreated={() => setVersion(value => value + 1)} onWorkspaceDeleted={item => {
      setWorkspaces(current => current.filter(workspace => workspace.id !== item.id))
      setWorkspaceId(current => String(current) === String(item.id) ? '' : current)
      setVersion(value => value + 1)
    }} />}
    {tab === 'admin-users' && <section className="space-y-4">
      <label className="card block text-sm font-semibold text-slate-700">Байгууллага, клубээр шүүх<select className="input mt-2 max-w-lg" value={workspaceId} disabled={loading || usersSaving} onChange={event => { setWorkspaceId(event.target.value); setUsersSuccess('') }}><option value="">Бүх хэрэглэгч</option>{workspaces.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
      {!workspaceId && <p className="text-sm text-slate-500">Хэрэглэгч нэмэхийн тулд байгууллага эсвэл клуб сонгоно уу.</p>}
      {usersSuccess && <p role="status" className="rounded-xl bg-green-50 p-4 text-sm text-green-700">{usersSuccess}</p>}
      {usersError && <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">{usersError}<button type="button" className="btn-ghost ml-3" onClick={() => setUsersVersion(value => value + 1)}>Дахин ачаалах</button></div>}
      {usersLoading ? <p role="status" className="text-sm text-slate-500">Бүртгэлүүдийг ачаалж байна…</p> : usersWorkspaceId === workspaceId && <fieldset disabled={usersSaving} className="min-w-0"><UserTable key={workspaceId} users={users} onSave={createUser} onDelete={deleteUser} canManage platformMode allowCreate={!!workspaceId} workspace={workspaces.find(item => String(item.id) === workspaceId)} /></fieldset>}
    </section>}
    {tab === 'admin-profile' && <div className="w-full min-w-0"><ProfileCard me={me} compact onLogout={onLogout} /></div>}
  </AppLayout>
}
