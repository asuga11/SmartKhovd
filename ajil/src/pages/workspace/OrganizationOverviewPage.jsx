import { useEffect, useState } from 'react'
import { api } from '../../services/apiClient.js'

import { localDateInput } from '../../utils/dates.js'
import { hasFeature } from '../../utils/workspaceFeatures.js'
import JobTable from '../../components/jobs/JobTable.jsx'
import { Button, Icon, Stat } from '../../components/ui/index.jsx'

const requestStatus = { NEW: 'Хүлээгдэж буй', ACCEPTED: 'Зөвшөөрсөн', REJECTED: 'Татгалзсан' }
const requestStatusStyle = {
  NEW: 'bg-amber-50 text-amber-800 ring-amber-200',
  ACCEPTED: 'bg-emerald-50 text-emerald-800 ring-emerald-200',
  REJECTED: 'bg-rose-50 text-rose-800 ring-rose-200',
}
export default function OrganizationOverviewPage({ workspace, canManage, go, onOpenJob }) {
  const [departmentId, setDepartmentId] = useState('')
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)
  const [opening, setOpening] = useState(false)
  const workspaceId = workspace?.id
  const showJobs = hasFeature(workspace?.moduleCodes, 'JOBS')
  const showRequests = hasFeature(workspace?.moduleCodes, 'REQUESTS')
  const showDepartments = hasFeature(workspace?.moduleCodes, 'DEPARTMENTS')
  const showMembers = hasFeature(workspace?.moduleCodes, 'MEMBERS')

  useEffect(() => {
    let active = true
    if (!workspaceId || workspace?.type !== 'ORGANIZATION' || !canManage) return
    setLoading(true); setError('')
    api.organizationOverview(workspaceId, showDepartments ? departmentId : '').then(result => {
      if (active) setData(result)
    }).catch(e => { if (active) setError(e.message || 'Мэдээлэл ачаалсангүй.') })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [workspaceId, workspace?.type, canManage, departmentId, showDepartments, reload])

  if (!workspaceId || workspace?.type !== 'ORGANIZATION') return <p className="card text-sm text-slate-600">Байгууллага сонгоно уу.</p>
  if (!canManage) return <p className="card text-sm text-slate-600">Байгууллагын хяналтын эрхгүй байна.</p>

  const selected = data?.departments.find(item => String(item.id) === departmentId)
  const label = !showDepartments ? 'Нэгжийн тайлан' : selected?.name || (departmentId === '0' ? 'Хэлтэс оноогоогүй' : 'Бүх хэлтэс')
  const jobs = data?.jobs || []
  const today = localDateInput()
  const overdue = jobs.filter(job => job.due && String(job.due).slice(0, 10) < today && !['done', 'cancelled'].includes(job.status)).length
  const activeJobs = jobs.filter(job => job.status !== 'cancelled')
  const jobStateCounts = [
    { label: 'Дууссан', value: activeJobs.filter(job => job.status === 'done').length, color: 'bg-emerald-500' },
    { label: 'Явцтай', value: activeJobs.filter(job => job.status === 'progress').length, color: 'bg-blue-500' },
    { label: 'Шинэ', value: activeJobs.filter(job => job.status === 'new').length, color: 'bg-amber-400' },
  ]
  const completionPercent = activeJobs.length ? Math.round((jobStateCounts[0].value / activeJobs.length) * 100) : 0
  const stats = data ? [
    ...(showMembers ? [['Идэвхтэй ажилтан', data.members.length]] : []),
    ...(showJobs ? [['Нийт ажил', jobs.length], ['Дууссан ажил', jobs.filter(job => job.status === 'done').length], ['Хугацаа хэтэрсэн', overdue]] : []),
    ...(showRequests ? [['Хүлээгдэж буй хүсэлт', data.requests.filter(request => request.status === 'NEW').length]] : []),
  ] : []

  const open = async job => {
    if (opening) return
    setOpening(true)
    try { await onOpenJob(job) } catch (error) { setError(error?.message || 'Ажлыг нээж чадсангүй.') } finally { setOpening(false) }
  }

  return <section className="space-y-5">
    <div className="overflow-hidden rounded-xl border border-divider bg-gradient-to-r from-blue-50 via-white to-emerald-50 shadow-sm">
      <div className="p-4 sm:p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex min-w-0 items-center gap-3">
            {workspace.logoUrl ? <img src={workspace.logoUrl} alt={`${workspace.name}-ийн лого`} className="h-14 w-14 shrink-0 rounded-xl border border-divider bg-white object-contain p-1.5 shadow-sm" /> : <span aria-hidden className="grid h-14 w-14 shrink-0 place-items-center rounded-xl bg-brand text-base font-bold text-white shadow-sm">{workspace.name.slice(0, 2).toUpperCase()}</span>}
            <div className="min-w-0"><p className="text-[11px] font-bold uppercase tracking-[.12em] text-brand">Удирдлагын самбар</p><h2 className="mt-1 break-words text-xl font-bold text-ink sm:text-2xl">{workspace.name}</h2><p className="mt-1 text-sm text-slate-600">{data ? [showDepartments && `${data.departments.length} хэлтэс`, showMembers && `${data.members.length} идэвхтэй ажилтан`].filter(Boolean).join(' · ') || 'Нэгжийн тайлан' : 'Нэгжийн тайлан'}</p></div>
          </div>
          <div className="flex flex-wrap gap-2 sm:shrink-0">
            {hasFeature(workspace?.moduleCodes, 'DEPARTMENTS') && <Button type="button" size="sm" leftIcon={<Icon n="catalog" size="sm" />} onClick={() => go('organization-departments')}>Хэлтсүүд</Button>}
            {hasFeature(workspace?.moduleCodes, 'MEMBERS') && <Button type="button" size="sm" variant="secondary" leftIcon={<Icon n="users" size="sm" />} onClick={() => go('members')}>Ажилтнууд</Button>}
          </div>
        </div>
      </div>
      <div className="grid gap-3 border-t border-divider bg-white/70 p-4 sm:p-5 md:grid-cols-[minmax(0,1fr)_auto] md:items-end">
        {showDepartments && <label className="block min-w-0 max-w-xl text-xs font-semibold text-slate-600">Тайлангийн хамрах хүрээ
          <select className="input mt-1.5 bg-white" value={departmentId} onChange={event => setDepartmentId(event.target.value)}>
            <option value="">Бүх хэлтэс</option><option value="0">Хэлтэс оноогоогүй</option>
            {(data?.departments || []).map(item => <option key={item.id} value={item.id}>{item.name}{item.isActive ? '' : ' · Идэвхгүй'}</option>)}
          </select>
        </label>}
        <Button type="button" size="sm" variant="secondary" disabled={loading} loading={loading} leftIcon={<Icon n="hist" size="sm" />} onClick={() => setReload(value => value + 1)}>{loading ? 'Шинэчилж байна…' : 'Шинэчлэх'}</Button>
        {showDepartments && <p className="text-xs leading-5 text-slate-500 md:col-span-2">Тайланг сонгосон хэлтсээр шүүнэ.</p>}
      </div>
    </div>
    {error && <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800"><p>{error}</p><button type="button" className="btn-ghost btn-sm" onClick={() => { setDepartmentId(''); setReload(value => value + 1) }}>Дахин ачаалах</button></div>}
    {loading ? <div role="status" aria-label="Тайлан ачаалж байна" className="space-y-4"><div className="grid grid-cols-2 gap-3 xl:grid-cols-5">{Array.from({ length: 5 }, (_, index) => <div key={index} className="card min-h-28"><div className="skeleton h-3 w-2/3" /><div className="skeleton mt-5 h-8 w-1/3" /></div>)}</div><div className="card h-48"><div className="skeleton h-4 w-40" /><div className="skeleton mt-6 h-24 w-full" /></div></div> : !error && data && <>
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-divider pb-3"><div><p className="eyebrow">Сонгосон хүрээ</p><h2 className="mt-1 text-lg font-bold text-ink">{label}</h2></div>{selected && <span className="rounded-lg border border-divider bg-white px-3 py-2 text-sm text-slate-600">{selected.managerTitle || 'Хэлтсийн удирдлага'}: <strong className="text-ink">{selected.managerName || 'Томилоогүй'}</strong></span>}</div>
      <div className="grid grid-cols-2 gap-3 xl:grid-cols-3">{stats.map(([name, value], index) => <Stat key={name} label={name} value={value} tone={index === 1 ? "primary" : index === 2 ? "teal" : index === 3 ? "amber" : "blue"} icon={index === 0 ? "users" : index === 4 ? "req" : "tasks"} />)}</div>
      {showJobs && <section aria-labelledby="job-progress-title" className="rounded-xl border border-divider bg-white p-4 shadow-sm sm:p-5">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div><h3 id="job-progress-title" className="font-semibold text-ink">Ажлын гүйцэтгэл</h3><p className="mt-1 text-sm text-slate-500">Цуцлагдсан ажлыг тооцоогүй</p></div>
          <p className="text-sm font-semibold text-slate-700"><span className="text-2xl font-bold text-ink tabular-nums">{completionPercent}%</span><span className="ml-2 text-slate-500">{jobStateCounts[0].value} / {activeJobs.length} дууссан</span></p>
        </div>
        <div role="progressbar" aria-label="Дууссан ажлын хувь" aria-valuenow={completionPercent} aria-valuemin={0} aria-valuemax={100} className="mt-4 flex h-3 overflow-hidden rounded-full bg-slate-100">
          {jobStateCounts.map(state => <span key={state.label} className={`${state.color} transition-[width] duration-500 motion-reduce:transition-none`} style={{ width: `${activeJobs.length ? (state.value / activeJobs.length) * 100 : 0}%` }} />)}
        </div>
        <ul className="mt-3 flex flex-wrap gap-x-5 gap-y-2">
          {jobStateCounts.map(state => <li key={state.label} className="flex items-center gap-2 text-xs text-slate-600"><span aria-hidden className={`h-2.5 w-2.5 rounded-full ${state.color}`} />{state.label}<strong className="tabular-nums text-ink">{state.value}</strong></li>)}
        </ul>
      </section>}
      {!showJobs && !showRequests && !showDepartments && !showMembers && <p role="status" className="card text-sm text-slate-500">Харуулах тайлангийн мэдээлэл алга.</p>}
      <div className={`grid items-start gap-6 ${(showJobs || showRequests) && (showDepartments || showMembers) ? 'xl:grid-cols-[minmax(0,1.65fr)_minmax(280px,.85fr)]' : ''}`}>
        {(showJobs || showRequests) && <div className="min-w-0 space-y-6">
          {showJobs && <section className="space-y-3">
            <div className="flex items-center justify-between gap-3 border-b border-divider pb-2"><div><h3 className="font-semibold text-ink">Ажлууд</h3><p className="mt-1 text-xs text-slate-500">Сонгосон хүрээний төлөв, хариуцагч, хугацаа</p></div><span className="rounded-full bg-blue-50 px-2.5 py-1 text-xs font-semibold text-blue-700">{jobs.length}</span></div>
            <fieldset disabled={opening || !hasFeature(workspace?.moduleCodes, 'JOBS')} className="min-w-0"><JobTable key={departmentId} tasks={jobs} onOpen={open} sortDirector /></fieldset>
          </section>}
          {showRequests && <section className="space-y-3">
            <div className="flex items-center justify-between gap-3 border-b border-divider pb-2"><div><h3 className="font-semibold text-ink">Хүсэлтүүд</h3><p className="mt-1 text-xs text-slate-500">Сонгосон хүрээний үйлчилгээний хүсэлтүүд</p></div><span className="rounded-full bg-amber-50 px-2.5 py-1 text-xs font-semibold text-amber-800">{data.requests.length}</span></div>
            {data.requests.length ? <ul className="space-y-2">{data.requests.map(request => <li key={request.id} className="flex flex-wrap items-start justify-between gap-3 rounded-lg border border-divider bg-white p-4 shadow-sm"><div className="min-w-0 flex-1"><p className="break-words font-medium text-ink">{request.title}</p><p className="mt-1 break-words text-xs text-slate-500">{request.requestCode} · {request.requesterName || 'Нэр бүртгээгүй'} · {request.orgDepartmentName || 'Хэлтэс оноогоогүй'}</p>{request.desc && <details className="mt-3 text-sm text-slate-600"><summary className="cursor-pointer font-medium text-brand">Дэлгэрэнгүй харах</summary><p className="mt-2 whitespace-pre-wrap break-words leading-6">{request.desc}</p></details>}</div><span className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-semibold ring-1 ring-inset ${requestStatusStyle[request.status] || 'bg-slate-50 text-slate-700 ring-slate-200'}`}>{requestStatus[request.status] || request.status}</span></li>)}</ul> : <p className="rounded-lg border border-dashed border-divider bg-white px-4 py-8 text-center text-sm text-slate-500">Энэ сонголтод хүсэлт алга.</p>}
          </section>}
        </div>}

        {(showDepartments || showMembers) && <aside className="min-w-0 space-y-6">
          {showDepartments && !departmentId && <section className="space-y-3"><div className="flex items-center justify-between gap-3 border-b border-divider pb-2"><div><h3 className="font-semibold text-ink">Харьяа хэлтсүүд</h3><p className="mt-1 text-xs text-slate-500">Хэлтсээр тайлан шүүх</p></div><span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-600">{data.departments.length}</span></div>
            {data.departments.length ? <ul className="space-y-2">{data.departments.map(department => <li key={department.id}><button type="button" onClick={() => setDepartmentId(String(department.id))} className="group w-full rounded-lg border border-divider bg-white p-4 text-left shadow-sm transition-[border-color,box-shadow] hover:border-blue-300 hover:shadow-md focus-visible:ring-2 focus-visible:ring-brand/40"><span className="flex items-center gap-3"><span aria-hidden className="grid h-9 w-9 shrink-0 place-items-center rounded-lg bg-blue-50 text-blue-700"><Icon n="catalog" size="sm" /></span><span className="min-w-0 flex-1"><span className="block break-words text-sm font-semibold text-ink">{department.name}</span><span className="mt-1 block truncate text-xs text-slate-500">{department.managerName || 'Удирдлага томилоогүй'}</span></span><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" className="h-4 w-4 shrink-0 text-slate-400 transition-transform group-hover:translate-x-0.5 group-hover:text-brand" aria-hidden="true"><path d="m9 18 6-6-6-6" /></svg></span><span className="mt-3 flex items-center justify-between border-t border-divider pt-3 text-xs text-slate-500"><span>{[showMembers && `${data.members.filter(member => member.departmentId === department.id).length} ажилтан`, showJobs && `${jobs.filter(job => job.orgDepartmentId === department.id).length} ажил`].filter(Boolean).join(' · ')}</span><span className={`rounded-full px-2 py-0.5 font-semibold ${department.isActive ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'}`}>{department.isActive ? 'Идэвхтэй' : 'Идэвхгүй'}</span></span></button></li>)}</ul> : <div className="rounded-lg border border-dashed border-divider bg-white px-4 py-8 text-center"><Icon n="catalog" size="lg" className="mx-auto text-slate-300" /><p className="mt-2 text-sm font-medium text-slate-700">Хэлтэс бүртгээгүй байна</p>{hasFeature(workspace?.moduleCodes, 'DEPARTMENTS') && <Button type="button" size="sm" variant="secondary" className="mt-3" leftIcon={<Icon n="plus" size="sm" />} onClick={() => go('organization-departments')}>Хэлтэс нэмэх</Button>}</div>}
          </section>}
          {showMembers && <section className="space-y-3"><div className="flex items-center justify-between gap-3 border-b border-divider pb-2"><div><h3 className="font-semibold text-ink">Ажилтнууд</h3><p className="mt-1 text-xs text-slate-500">Сонгосон хүрээний идэвхтэй гишүүд</p></div><span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-600">{data.members.length}</span></div>
            {data.members.length ? <ul className="space-y-2">{data.members.map(member => <li key={member.id} className="flex min-w-0 items-center gap-3 rounded-lg border border-divider bg-white p-3"><span aria-hidden className="grid h-10 w-10 shrink-0 place-items-center rounded-full bg-emerald-50 text-sm font-bold text-emerald-800">{String(member.fullName || '?').trim().slice(0, 1).toUpperCase()}</span><div className="min-w-0"><p className="truncate text-sm font-semibold text-ink">{member.fullName || 'Нэр бүртгээгүй'}</p><p className="mt-0.5 truncate text-xs text-slate-600">{String(member.position || '').trim() || 'Албан тушаал бүртгээгүй'}</p>{showDepartments && <p className="mt-1 truncate text-xs text-slate-400">{member.departmentName || 'Хэлтэс оноогоогүй'}</p>}</div></li>)}</ul> : <p className="rounded-lg border border-dashed border-divider bg-white px-4 py-8 text-center text-sm text-slate-500">Энэ сонголтод идэвхтэй ажилтан алга.</p>}
          </section>}
        </aside>}
      </div>
    </>}
  </section>
}
