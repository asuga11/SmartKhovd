import { useState, useEffect, useRef, useCallback, lazy, Suspense } from 'react'
import { authService } from '../services/authService.js'
import useAppData from '../hooks/useAppData.js'
import { canManageMembers, canUseMembersPage, navFor, titlesFor, isPlatformAccount, entryTabFor } from '../utils/navigation.js'
import AppLayout from '../components/layout/AppLayout.jsx'
import LoginPage from '../pages/auth/LoginPage.jsx'
import DashboardPage from '../pages/shared/DashboardPage.jsx'
import ProfileCard from '../components/profile/ProfileCard.jsx'
import RequestBoard from '../components/requests/RequestBoard.jsx'
import { WorkCategoriesPage } from '../pages/moderator/WorkCategoriesPage.jsx'
import JobTable from '../components/jobs/JobTable.jsx'
import JobForm from '../components/jobs/JobForm.jsx'
import JobDetails from '../components/jobs/JobDetails.jsx'
import MembersPage from '../pages/workspace/MembersPage.jsx'
import OrganizationDepartmentsPage from '../pages/workspace/OrganizationDepartmentsPage.jsx'
import { Icon } from '../components/ui/index.jsx'
import { workspaceService } from '../services/workspaceService.js'
import { parseRoute } from '../utils/routes.js'
import useWorkspaceEmployment from '../hooks/useWorkspaceEmployment.js'
import OrganizationOverviewPage from '../pages/workspace/OrganizationOverviewPage.jsx'
import { hasFeature } from '../utils/workspaceFeatures.js'
import { workspaceIdentity } from '../utils/workspaceIdentity.js'
import NotificationsPage from '../pages/workspace/NotificationsPage.jsx'
import ReportExportPage from '../pages/workspace/ReportExportPage.jsx'
import MeetingsPage, { MeetingCheckInPage } from '../pages/workspace/MeetingsPage.jsx'
import WorkPlanPage from '../pages/workspace/WorkPlanPage.jsx'
import { workPlanService } from '../services/workPlanService.js'
import { fileService } from '../services/fileService.js'

const AdminApp = lazy(() => import('../pages/admin/AdminApp.jsx'))
const WORKSPACE_MEMBER_TABS = new Set(['members', 'organization-overview'])

export default function App() {
  const d = useAppData()
  const [me, setMe] = useState(null)
  const isAdmin = isPlatformAccount(me)
  const [boot, setBoot] = useState(!!authService.token())
  const [workspaces, setWorkspaces] = useState([])
  const [activeWorkspaceId, setActiveWorkspaceId] = useState(workspaceService.activeId() || '')
  const employment = useWorkspaceEmployment(isAdmin ? null : me?.id, activeWorkspaceId)
  const initialRoute = parseRoute(location.hash)
  const [tab, setTab] = useState(initialRoute.tab)
  const [open, setOpen] = useState(null)
  const [creating, setCreating] = useState(false)
  const [workSection, setWorkSection] = useState('jobs')
  const [taskFilter, setTaskFilter] = useState('all')
  const [dataLoaded, setDataLoaded] = useState(false)
  const selectedWorkspace = workspaces.find(workspace => String(workspace.id) === String(activeWorkspaceId))
  const [routeJobId, setRouteJobId] = useState(initialRoute.jobId)
  const [meetingScan, setMeetingScan] = useState(initialRoute.meetingScan)
  const dataRef = useRef(d)
  const completionSnapshot = useRef(null)
  const editingMeetingMinutes = useRef(false)
  const trackMeetingMinutesEditing = useCallback(editing => { editingMeetingMinutes.current = editing }, [])
  dataRef.current = d

  useEffect(() => {
    const onHashChange = () => {
      const route = parseRoute(location.hash)
      setTab(route.tab)
      setRouteJobId(route.jobId)
      setMeetingScan(route.meetingScan)
      setOpen(current => String(current?.id) === route.jobId ? current : null)
      setCreating(false)
    }
    window.addEventListener('hashchange', onHashChange)
    return () => window.removeEventListener('hashchange', onHashChange)
  }, [])

  const go = k => {
    setTaskFilter('all')
    location.hash = `erp/${k}`
    setTab(k)
    setOpen(null)
    setRouteJobId(null)
    setMeetingScan(null)
    setCreating(false)
    if (k === 'tasks' && me?.role === 'moderator') setWorkSection('categories')
  }

  const openJob = job => {
    if (['director', 'supporter'].includes(me?.role)) d.loadAssignees()
    setOpen(job)
    setRouteJobId(String(job.id))
    setCreating(false)
    setTab('tasks')
    location.hash = `erp/tasks/${encodeURIComponent(job.id)}`
  }

  const closeJob = () => {
    setOpen(null)
    setRouteJobId(null)
    location.hash = 'erp/tasks'
  }

  const enter = async (u, { freshLogin = false } = {}) => {
    setDataLoaded(false)
    setMe(u)
    d.reset()
    if (isPlatformAccount(u)) {
      workspaceService.setActiveId(null)
      setActiveWorkspaceId(''); setWorkspaces([]); setOpen(null); setRouteJobId(null)
      const adminTab = entryTabFor(u, parseRoute(location.hash).tab, freshLogin)
      setTab(adminTab); location.hash = adminTab.replace('admin-', 'admin/')
      return
    }
    if (u.role === 'moderator') setWorkSection('categories')

    const saved = workspaceService.activeId()
    workspaceService.setActiveId(null)
    const memberships = await workspaceService.list().catch(() => [])
    setWorkspaces(memberships)

    const scanWorkspaceId = parseRoute(location.hash).meetingScan?.workspaceId
    let selected = memberships.find(workspace => String(workspace.id) === scanWorkspaceId && workspace.moduleCodes?.includes('MEETINGS'))
      ?? memberships.find(workspace => String(workspace.id) === String(saved))
    if (!selected && memberships.length) selected = memberships[0]

    if (selected) {
      try {
        await workspaceService.switchTo(selected.id)
        workspaceService.setActiveId(selected.id)
        setActiveWorkspaceId(String(selected.id))
      } catch {
        selected = null
        workspaceService.setActiveId(null)
        setActiveWorkspaceId('')
      }
    } else {
      workspaceService.setActiveId(null)
      setActiveWorkspaceId('')
    }

    const scopedUser = workspaceIdentity(u, selected)
    setMe(scopedUser)
    if (scopedUser.role === 'moderator') setWorkSection('categories')
    const currentRoute = parseRoute(location.hash)
    const currentTab = currentRoute.tab
    const nextTab = selected ? entryTabFor(scopedUser, currentTab, freshLogin) : 'home'
    if (!currentRoute.meetingScan && (freshLogin || !selected || nextTab !== currentTab)) go(nextTab)

    if (selected) await d.load(scopedUser.role, scopedUser.id, selected.moduleCodes)
    setDataLoaded(true)
  }

  const logout = () => {
    authService.logout()
    setMe(null)
    setWorkspaces([])
    setActiveWorkspaceId('')
    setDataLoaded(false)
    d.reset()
    location.hash = isAdmin ? 'admin/login' : 'erp/login'
  }

  useEffect(() => {
    if (authService.token()) {
      authService.me().then(enter).catch(() => authService.logout()).finally(() => setBoot(false))
    } else {
      setBoot(false)
    }
  }, [])

  useEffect(() => {
    const activeWorkspace = workspaces.find(workspace => String(workspace.id) === String(activeWorkspaceId))
    const workspaceRole = String(activeWorkspace?.role || me?.activeWorkspace?.role || me?.membershipRole || '').trim().toUpperCase()
    const canManageWorkspace = canManageMembers(me?.role, workspaceRole, me?.apiRole === 'ADMIN')
    if (!me || isAdmin || !dataLoaded || meetingScan) return
    if (tab === 'members' && !canUseMembersPage(me, activeWorkspace)) { go('home'); return }
    if (tab === 'admin-workspaces') { go('home'); return }
    const allowed = navFor(me.role, activeWorkspace?.role, false, activeWorkspace?.type, activeWorkspace?.moduleCodes).some(item => item[0] === tab)
    if (!allowed || WORKSPACE_MEMBER_TABS.has(tab) && !canManageWorkspace) go('home')
  }, [me, tab, workspaces, activeWorkspaceId, dataLoaded, meetingScan])

  useEffect(() => {
    if (!dataLoaded || !activeWorkspaceId || !routeJobId || open) return
    const existing = d.tasks.find(job => String(job.id) === routeJobId)
    if (existing) {
      setOpen(existing)
      return
    }

    let active = true
    dataRef.current.loadJob(routeJobId).then(job => {
      if (!active) return
      if (job) setOpen(job)
      else {
        location.hash = 'tasks'
        setTab('tasks')
        setRouteJobId(null)
      }
    })
    return () => { active = false }
  }, [dataLoaded, activeWorkspaceId, routeJobId, open])

  useEffect(() => {
    if (!me || !dataLoaded || !activeWorkspaceId || me.role !== 'director' || !hasFeature(selectedWorkspace?.moduleCodes, 'JOBS')) {
      completionSnapshot.current = null
      return
    }

    let active = true
    const checkCompletions = async () => {
      if (!active || String(workspaceService.activeId() || '') !== String(activeWorkspaceId)) return
      try {
        const jobs = await dataRef.current.refreshJobs()
        if (!active || !Array.isArray(jobs)) return
        const previous = completionSnapshot.current
        if (previous) {
          const completed = jobs.filter(job => job.status === 'done' && !job.confirmed && previous.get(String(job.id)) !== 'done')
          if (completed.length) {
            dataRef.current.notify(completed.length === 1 ? `“${completed[0].title}” ажил дууслаа. Баталгаажуулна уу.` : `${completed.length} ажил дууслаа. Баталгаажуулна уу.`)
          }
        }
        completionSnapshot.current = new Map(jobs.map(job => [String(job.id), job.status]))
      } catch {
        // Тогтмол шалгалт дараагийн мөчлөгт дахин оролдоно.
      }
    }

    checkCompletions()
    const interval = window.setInterval(checkCompletions, 20000)
    return () => {
      active = false
      window.clearInterval(interval)
    }
  }, [me?.id, me?.role, activeWorkspaceId, dataLoaded, selectedWorkspace?.moduleCodes])

  if (boot || (me && !isAdmin && !dataLoaded)) return <div role="status" className="grid min-h-dvh place-items-center text-sm text-slate-500">Ачаалж байна…</div>
  if (!me) return <LoginPage key={tab.startsWith('admin-') ? 'admin' : 'erp'} platform={tab.startsWith('admin-')} meetingCheckIn={!!meetingScan} onLogin={user => enter(user, { freshLogin: true })} />
  if (isAdmin) return <Suspense fallback={<p className="p-8 text-sm text-slate-500">Админ хэсэг ачаалж байна…</p>}><AdminApp me={me} onLogout={logout} /></Suspense>

  const activeWorkspace = workspaces.find(workspace => String(workspace.id) === String(activeWorkspaceId))
  const workspaceRole = activeWorkspace?.role || me.role || ''
  const canManageWorkspace = canManageMembers(me.role, workspaceRole, isAdmin)
  const nav = navFor(me.role, activeWorkspace?.role, isAdmin, activeWorkspace?.type, activeWorkspace?.moduleCodes).filter(([key]) => key !== 'members' || canUseMembersPage(me, activeWorkspace))
  const [baseTitle, baseSub] = titlesFor(me.role)[tab] || titlesFor(me.role).home
  const title = tab === 'home' && !hasFeature(activeWorkspace?.moduleCodes, 'REPORTS') ? 'Эхлэл' : tab === 'tasks' && creating ? 'Ажил нэмэх' : tab === 'tasks' && open ? open.title : tab === 'tasks' && workSection === 'categories' ? 'Ажлын ангилал' : baseTitle
  const sub = tab === 'organization-overview' ? 'Нээлттэй сервисүүдийн тайлан.' : tab === 'members' ? 'Гишүүдийн мэдээллийг удирдана.' : tab === 'home' && !hasFeature(activeWorkspace?.moduleCodes, 'REPORTS') ? 'Өөрийн нэгжийн боломжуудыг сонгоно уу.' : tab === 'home' ? 'Нээлттэй сервисүүдийн мэдээлэл, тайлан.' : tab === 'tasks' && open ? `Ажлын код: ${open.code || open.id}` : tab === 'tasks' && creating ? 'Ажлын мэдээлэл, хариуцсан ажилтан болон хугацааг бүртгэнэ.' : baseSub
  const mine = d.tasks

  const page = () => {
    if (meetingScan) return dataLoaded && <MeetingCheckInPage key={meetingScan.token} scan={meetingScan} onBack={() => go('meetings')} />
    if (!nav.some(item => item[0] === tab)) return <p role="status" className="card text-sm text-slate-500">Энэ боломж таны нэгжид идэвхгүй байна.</p>
    if (tab === 'home' && !hasFeature(activeWorkspace?.moduleCodes, 'REPORTS')) return <section className="card space-y-4"><h2 className="text-lg font-semibold">{activeWorkspace?.name || 'Тавтай морил'}</h2><p className="text-sm text-slate-600">Өөрийн нэгжид нээгдсэн боломжуудаас сонгоно уу.</p><div className="flex flex-wrap gap-3">{nav.filter(([key]) => !['home', 'me'].includes(key)).map(([key, label]) => <button key={key} type="button" className="btn-ghost" onClick={() => go(key)}>{label}</button>)}</div></section>
    if (!activeWorkspaceId && !['home', 'me'].includes(tab)) return <p className="card text-sm text-slate-500">Танд идэвхтэй ажлын орчин холбогдоогүй байна. Байгууллагын удирдлагатай холбогдоно уу.</p>
    if (tab === 'notifications') return <NotificationsPage key={activeWorkspaceId} go={go} onOpenJob={async id => { const job = await d.loadJob(id); if (job) openJob(job) }} />
    if (tab === 'reports') return <ReportExportPage key={activeWorkspaceId} workspace={activeWorkspace} me={me} />
    if (tab === 'meetings' && activeWorkspace?.moduleCodes?.includes('MEETINGS')) return <MeetingsPage key={activeWorkspaceId} workspaceId={activeWorkspaceId} canManage={canManageWorkspace} userId={me.id} onEditingMinutesChange={trackMeetingMinutesEditing} />
    if (tab === 'organization-overview') return <OrganizationOverviewPage key={activeWorkspaceId} workspace={activeWorkspace} canManage={canManageWorkspace} go={go} onOpenJob={async job => { const full = await d.loadJob(job.id); if (full) openJob(full) }} />
    if (tab === 'organization-departments') return <OrganizationDepartmentsPage key={activeWorkspaceId} workspace={activeWorkspace} canManage={canManageWorkspace} />
    if (tab === 'work-plans') return <WorkPlanPage key={activeWorkspaceId} users={d.assignees} departments={d.departments} onLoadPlans={workPlanService.list} onCreatePlan={workPlanService.create} onUploadFile={fileService.uploadToJob} onOpenJob={openJob} />
    if (tab === 'home') return <DashboardPage readOnlyJobs={!hasFeature(activeWorkspace?.moduleCodes, 'JOBS')} readOnlyRequests={!hasFeature(activeWorkspace?.moduleCodes, 'REQUESTS')} me={me} tasks={d.tasks} requests={d.requests} go={go} onOpen={openJob} onFilterTasks={status => { go('tasks'); setWorkSection('jobs'); setTaskFilter(status) }} />
    if (tab === 'me') return <div className="w-full min-w-0"><ProfileCard me={me} workspace={activeWorkspace} employment={employment} onLogout={logout} /></div>
    if (tab === 'members') return <MembersPage key={activeWorkspaceId} workspaceId={activeWorkspaceId} workspace={activeWorkspace} me={me} />
    if (tab === 'req') return <RequestBoard jobsEnabled={hasFeature(activeWorkspace?.moduleCodes, 'JOBS')} me={me} users={d.assignees} departments={d.departments} requests={d.requests} canSend={me.role === 'supporter'} actions={d.actions} />
    if (tab === 'hist') return <JobTable tasks={mine.filter(t => t.status === 'done')} onOpen={openJob} />
    if (creating) return <JobForm departments={d.departments} assignmentDepartments={d.assignmentDepartments} users={d.assignees} requests={d.requests} onCancel={() => setCreating(false)} onSave={async f => { const created = await d.create(f); if (created) setCreating(false); return !!created }} />
    if (open) return <JobDetails t={open} me={me} users={d.assignees} onAssign={async (task, userId) => { const updated = await d.assign(task, userId); if (updated) setOpen(updated); return updated }} onComment={d.commentJob} onLoadExtras={d.loadJobExtras} onDownloadFile={d.downloadFile} onPreviewFile={d.previewFile} onAccept={async t => { const s = await d.accept(t); s && setOpen(s) }} onStatusChange={async (t, status) => { const s = await d.updateStatus(t, status); s && setOpen(s) }} onConfirm={async t => { const s = await d.confirm(t); s && setOpen(s) }} onCancel={async (task, reason) => { const updated = await d.cancel(task, reason); if (updated) setOpen(updated); return updated }} onUpload={async (t, f) => { const s = await d.upload(t, f); if (s) setOpen(s); return s }} onBack={closeJob} />

    const canManageCategories = ['MODERATOR', 'DIRECTOR'].includes(me.apiRole)
    if (tab === 'tasks') {
      return (
        <div className="space-y-4">
          {(
            <div role="tablist" aria-label="Ажлын хэсэг сонгох" className="inline-flex rounded-xl bg-slate-100 p-1">
              {[['jobs', 'Ажил'], ['categories', 'Ангилал']].map(([key, label]) => (
                <button
                  key={key}
                  role="tab"
                  aria-selected={workSection === key}
                  tabIndex={workSection === key ? 0 : -1}
                  onKeyDown={event => {
                    if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
                    event.preventDefault()
                    const next = event.key === 'Home' ? 'jobs' : event.key === 'End' ? 'categories' : key === 'jobs' ? 'categories' : 'jobs'
                    setWorkSection(next)
                    event.currentTarget.parentElement.querySelector(`[data-work-tab="${next}"]`)?.focus()
                  }}
                  data-work-tab={key}
                  type="button"
                  onClick={() => setWorkSection(key)}
                  className={`rounded-lg px-4 py-2 text-sm font-medium ${workSection === key ? 'bg-white text-ink shadow-sm' : 'text-slate-500 hover:text-ink'}`}
                >
                  {label}
                </button>
              ))}
            </div>
          )}

          {workSection === 'categories' ? (
            <WorkCategoriesPage
              departments={d.departments}
              canEdit={canManageCategories}
              canDelete={me.apiRole === 'MODERATOR'}
              onSaveDepartment={d.saveDepartment}
              onDeleteDepartment={d.deleteDepartment}
            />
          ) : (
            <div className="space-y-3">
              {['DIRECTOR', 'SUPPORTER'].includes(me.apiRole) && (
                <button className="btn" onClick={async () => { if (await d.loadAssignees()) setCreating(true) }}>
                  <Icon n="plus" c="mr-1 h-4 w-4" />
                  Ажил нэмэх
                </button>
              )}
              <JobTable
                key={taskFilter}
                initialStatus={taskFilter}
                tasks={mine}
                onOpen={openJob}
                sortDirector={me.role === 'director'}
                userId={me.id}
                userRole={me.role}
                onAccept={async task => { await d.accept(task) }}
                onCancel={d.cancel}
              />
            </div>
          )}
        </div>
      )
    }

    return <DashboardPage readOnlyJobs={!hasFeature(activeWorkspace?.moduleCodes, 'JOBS')} readOnlyRequests={!hasFeature(activeWorkspace?.moduleCodes, 'REQUESTS')} me={me} tasks={d.tasks} requests={d.requests} go={go} onOpen={openJob} onFilterTasks={status => { go('tasks'); setWorkSection('jobs'); setTaskFilter(status) }} />
  }

  const confirmLeavingMinutes = () => !editingMeetingMinutes.current ||
    window.confirm('Хадгалаагүй тэмдэглэл байна. Энэ хэсгээс гарах уу?')

  return (
    <AppLayout
      me={me}
      employment={employment}
      nav={nav}
      tab={tab}
      go={key => { if (!(editingMeetingMinutes.current && key === tab) && confirmLeavingMinutes()) go(key) }}
      title={title}
      sub={sub}
      toast={d.toast}
      onLogout={() => { if (confirmLeavingMinutes()) logout() }}
      workspaces={workspaces}
      activeWorkspaceId={activeWorkspaceId}
    >
      {!activeWorkspaceId && tab === 'home' && <p role="status" className="page-message mb-5">Танд идэвхтэй ажлын орчин холбогдоогүй байна. Байгууллагын удирдлагатай холбогдоно уу.</p>}
      {activeWorkspaceId && d.loadError && <div role="alert" className="page-message is-error mb-5"><p>{d.loadError}</p><button type="button" className="btn-ghost" disabled={d.loading} onClick={() => d.load(me.role, me.id, activeWorkspace?.moduleCodes)}>Дахин ачаалах</button></div>}
      {d.loading ? <div role="status" className="page-message is-loading"><span>Мэдээлэл ачаалж байна…</span></div> : page()}
    </AppLayout>
  )
}


