import { useCallback, useEffect, useMemo, useState } from 'react'
import { ATTACHMENT_ACCEPT, ATTACHMENT_HINT } from '../../utils/attachments.js'

const blankTask = (title = '') => ({ title, desc: '', assignedTo: '', dueDate: '', departmentId: '', isImportant: false, files: [] })
const dayName = date => date ? new Intl.DateTimeFormat('mn-MN', { dateStyle: 'full' }).format(new Date(`${date}T12:00:00`)) : 'Хугацаа товлоогүй'
const fileSize = size => size < 1024 * 1024 ? `${Math.ceil(size / 1024)} KB` : `${(size / 1024 / 1024).toFixed(1)} MB`
const statusName = status => ({ new: 'Шинэ', accepted: 'Хүлээн авсан', progress: 'Явцад', done: 'Дууссан', cancelled: 'Цуцалсан' })[status] || status || 'Шинэ'

export default function WorkPlanPage({ users = [], departments = [], onLoadPlans, onCreatePlan, onUploadFile, onOpenJob }) {
  const [title, setTitle] = useState('')
  const [tasks, setTasks] = useState([blankTask()])
  const [entryMode, setEntryMode] = useState('detailed')
  const [quickText, setQuickText] = useState('')
  const [plans, setPlans] = useState([])
  const [planFilter, setPlanFilter] = useState('all')
  const [categoryFilter, setCategoryFilter] = useState('all')
  const [view, setView] = useState('day')
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const updateTask = (index, key, value) => setTasks(current => current.map((task, i) => i === index ? { ...task, [key]: value } : task))

  const refresh = useCallback(async () => {
    setLoading(true); setError('')
    try { setPlans(await onLoadPlans()); setPage(0) }
    catch (err) { setError(err?.message || 'Төлөвлөгөөг ачаалж чадсангүй.') }
    finally { setLoading(false) }
  }, [onLoadPlans])
  useEffect(() => { refresh() }, [refresh])

  const changeEntryMode = mode => {
    if (mode === entryMode) return
    if (mode === 'quick') setQuickText(tasks.map(task => task.title.trim()).filter(Boolean).join('\n'))
    else {
      const titles = quickText.split(/\r?\n/).map(value => value.trim()).filter(Boolean)
      setTasks(titles.length ? titles.map((value, index) => ({ ...(tasks[index] || blankTask()), title: value })) : tasks.length ? tasks : [blankTask()])
    }
    setEntryMode(mode)
    setError('')
  }

  const submit = async event => {
    event.preventDefault()
    const planName = title.trim()
    const quickTitles = quickText.split(/\r?\n/).map(value => value.trim()).filter(Boolean)
    const rows = entryMode === 'quick' ? quickTitles.map(value => blankTask(value)) : tasks.filter(task => task.title.trim())
    if (!planName) return setError('Төлөвлөгөөний нэрээ оруулна уу.')
    if (!rows.length) return setError('Дор хаяж нэг ажлын нэр оруулна уу.')
    if (rows.length > 30) return setError('Нэг төлөвлөгөөнд 30 хүртэл ажил оруулна.')
    if (rows.some(task => task.title.length > 200)) return setError('Ажлын нэр 200 тэмдэгтээс хэтрэхгүй.')
    setSaving(true); setMessage(''); setError('')
    try {
      const created = await onCreatePlan({ title: planName, tasks: rows })
      const uploadErrors = []
      const savedTasks = []
      for (const [index, job] of created.tasks.entries()) {
        let savedJob = job
        for (const file of rows[index].files || []) {
          try { savedJob = { ...savedJob, ...await onUploadFile(job.id, file) } }
          catch { uploadErrors.push(`${job.title}: ${file.name}`) }
        }
        savedTasks.push(savedJob)
      }
      const savedPlan = { ...created, tasks: savedTasks }
      setPlans(current => [savedPlan, ...current])
      setPlanFilter(String(savedPlan.id))
      setCategoryFilter('all')
      setPage(0)
      setMessage(uploadErrors.length
        ? `Төлөвлөгөө болон ${created.tasks.length} ажил хадгалагдлаа. ${uploadErrors.length} файл хавсаргаж чадсангүй (${uploadErrors.join(', ')}). Тухайн ажлын дэлгэрэнгүйгээс дахин хавсаргаж болно.`
        : `“${savedPlan.title}” төлөвлөгөө ${savedPlan.tasks.length} ажлын хамт хадгалагдлаа.`)
      setTitle(''); setTasks([blankTask()]); setQuickText('')
    } catch (err) { setError(err?.message || 'Төлөвлөгөөг хадгалж чадсангүй.') }
    finally { setSaving(false) }
  }

  const categories = useMemo(() => {
    const found = new Map()
    plans.flatMap(plan => plan.tasks || []).forEach(task => {
      if (task.departmentId && task.departmentName) found.set(String(task.departmentId), task.departmentName)
    })
    return [...found].map(([id, name]) => ({ id, name })).sort((a, b) => a.name.localeCompare(b.name, 'mn'))
  }, [plans])
  const visiblePlans = plans.filter(plan => planFilter === 'all' || String(plan.id) === planFilter)
  const visibleTasks = visiblePlans.flatMap(plan => (plan.tasks || []).map(task => ({ ...task, planTitle: plan.title })))
    .filter(task => categoryFilter === 'all' || String(task.departmentId || '') === categoryFilter)
  const tasksForView = view === 'important' ? visibleTasks.filter(task => task.isImportant) : visibleTasks
  const pageCount = Math.ceil(tasksForView.length / 2)
  const currentPage = Math.min(page, Math.max(0, pageCount - 1))
  const pageTasks = tasksForView.slice(currentPage * 2, currentPage * 2 + 2)
  const grouped = useMemo(() => {
    const groups = new Map()
    for (const task of pageTasks) {
      const key = view === 'category' ? task.departmentName || 'Ангилалгүй' : task.due || 'no-date'
      if (!groups.has(key)) groups.set(key, [])
      groups.get(key).push(task)
    }
    return [...groups].sort(([a], [b]) => {
      if (view === 'category') return a.localeCompare(b, 'mn')
      if (a === 'no-date') return 1
      if (b === 'no-date') return -1
      return a.localeCompare(b)
    })
  }, [pageTasks, view])

  return <div className="space-y-5">
    <form onSubmit={submit} className="card space-y-5">
      <header><h2 className="text-lg font-semibold">Ажлын төлөвлөгөө гаргах</h2><p className="mt-1 text-sm text-slate-500">Төлөвлөгөө болон доторх ажлууд backend-д хамт хадгалагдана. Ажил тус бүрт хугацаа, ангилал, хариуцах хүн, чухлын тэмдэглэгээ өгнө.</p></header>
      <label className="block space-y-1 text-sm font-medium">Төлөвлөгөөний нэр<input className="input" required maxLength={200} value={title} onChange={event => setTitle(event.target.value)} placeholder="Жишээ: 2027 оны 1-р улирлын ажлын төлөвлөгөө" /></label>
      <div role="group" aria-label="Ажил оруулах арга" className="flex flex-wrap gap-2 border-b border-divider pb-3">
        {[['detailed', 'Дэлгэрэнгүй оруулах'], ['quick', 'Жагсаалтаар хурдан оруулах']].map(([key, label]) => <button key={key} type="button" aria-pressed={entryMode === key} onClick={() => changeEntryMode(key)} className={`rounded-lg px-4 py-2 text-sm font-medium ${entryMode === key ? 'bg-brand text-white' : 'bg-slate-100 text-slate-600 hover:text-ink'}`}>{label}</button>)}
      </div>
      {entryMode === 'quick' ? <div className="space-y-2"><label className="block space-y-1 text-sm font-medium">Ажлын нэрүүд<textarea className="input min-h-36" required value={quickText} onChange={event => setQuickText(event.target.value)} placeholder={'Жишээ:\nТайлан боловсруулах\nХурлын бэлтгэл хангах'} /><span className="block text-xs font-normal text-slate-500">Нэг мөрөнд нэг ажил бичнэ. Ажил бүр тусдаа даалгавар болно. Нэг төлөвлөгөөнд 30 хүртэл ажил оруулна.</span></label></div> : <div className="grid gap-3 md:grid-cols-2">
        {tasks.map((task, index) => <section key={index} className="rounded-xl border border-divider p-4 space-y-3" aria-label={`Төлөвлөсөн ажил ${index + 1}`}>
          <div className="flex items-center justify-between"><h3 className="font-semibold">Ажил {index + 1}</h3>{tasks.length > 1 && <button type="button" className="text-sm text-danger" disabled={saving} onClick={() => setTasks(current => current.filter((_, i) => i !== index))}>Устгах</button>}</div>
          <label className="block space-y-1 text-sm">Ажлын нэр<input className="input" required maxLength={200} value={task.title} onChange={event => updateTask(index, 'title', event.target.value)} placeholder="Хийх ажлын нэр" /></label>
          <label className="block space-y-1 text-sm">Тайлбар<textarea className="input min-h-20" maxLength={2000} value={task.desc} onChange={event => updateTask(index, 'desc', event.target.value)} placeholder="Гүйцэтгэх зүйл, хүлээгдэж буй үр дүн" /></label>
          <div className="grid gap-3 sm:grid-cols-3">
            <label className="block space-y-1 text-sm">Хариуцах хүн<select className="input" value={task.assignedTo} onChange={event => updateTask(index, 'assignedTo', event.target.value)}><option value="">Дараа томилно</option>{users.map(user => <option key={user.id} value={user.id}>{user.fullName || user.name}</option>)}</select></label>
            <label className="block space-y-1 text-sm">Дуусгах хугацаа<input className="input" type="date" value={task.dueDate} onChange={event => updateTask(index, 'dueDate', event.target.value)} /></label>
            <label className="block space-y-1 text-sm">Ажлын ангилал<select className="input" value={task.departmentId} onChange={event => updateTask(index, 'departmentId', event.target.value)}><option value="">Ангилалгүй</option>{departments.map(dept => <option key={dept.id} value={dept.id}>{dept.name}</option>)}</select></label>
          </div>
          <label className="inline-flex items-center gap-2 text-sm font-medium"><input type="checkbox" checked={task.isImportant} onChange={event => updateTask(index, 'isImportant', event.target.checked)} />Чухал ажил</label>
          <label className="block space-y-1 text-sm">Файл хавсаргах<input key={`${index}-${task.files.map(file => file.name).join('|')}`} className="input" type="file" accept={ATTACHMENT_ACCEPT} multiple disabled={saving} onChange={event => updateTask(index, 'files', Array.from(event.target.files || []))} /><span className="block text-xs text-slate-500">{ATTACHMENT_HINT}</span></label>
          {!!task.files.length && <ul className="space-y-1">{task.files.map((file, fileIndex) => <li key={`${file.name}-${fileIndex}`} className="flex items-center gap-2 text-xs text-slate-600"><span className="min-w-0 flex-1 truncate">{file.name} · {fileSize(file.size)}</span><button type="button" className="text-danger" disabled={saving} onClick={() => updateTask(index, 'files', task.files.filter((_, i) => i !== fileIndex))} aria-label={`${file.name} файлыг хасах`}>Хасах</button></li>)}</ul>}
        </section>)}
        <button type="button" className="btn-ghost" disabled={saving || tasks.length >= 30} onClick={() => setTasks(current => [...current, blankTask()])}>＋ Ажил нэмэх</button>
      </div>}
      <div className="flex flex-wrap items-center gap-2"><button className="btn" disabled={saving || !title.trim() || (entryMode === 'quick' ? !quickText.trim() : !tasks.some(task => task.title.trim()))}>{saving ? 'Хадгалж байна…' : 'Төлөвлөгөө хадгалах'}</button><span className="text-xs text-slate-500">{entryMode === 'quick' ? `${quickText.split(/\r?\n/).filter(line => line.trim()).length} ажил` : `${tasks.length}/30 ажил`}</span></div>
      {error && <p role="alert" className="text-sm text-red-700">{error}</p>}{message && <p role="status" className="text-sm text-green-800">{message}</p>}
    </form>

    <section className="card space-y-4" aria-labelledby="saved-work-plans-title">
      <header><h2 id="saved-work-plans-title" className="text-lg font-semibold">Хадгалсан ажлын төлөвлөгөө</h2><p className="mt-1 text-sm text-slate-500">Өдөр, ажлын ангилал эсвэл чухал ажлаар нь харна.</p></header>
      <div className="grid gap-3 sm:grid-cols-2">
        <label className="block space-y-1 text-sm">Төлөвлөгөө<select className="input" value={planFilter} onChange={event => { setPlanFilter(event.target.value); setPage(0) }}><option value="all">Бүх төлөвлөгөө</option>{plans.map(plan => <option key={plan.id} value={plan.id}>{plan.title}</option>)}</select></label>
        <label className="block space-y-1 text-sm">Ангиллаар шүүх<select className="input" value={categoryFilter} onChange={event => { setCategoryFilter(event.target.value); setPage(0) }}><option value="all">Бүх ангилал</option>{categories.map(category => <option key={category.id} value={category.id}>{category.name}</option>)}</select></label>
      </div>
      <div role="group" aria-label="Төлөвлөгөө харах хэлбэр" className="flex flex-wrap gap-2">
        {[['day', 'Өдөр өдрөөр'], ['category', 'Ангиллаар'], ['important', 'Чухал ажлууд']].map(([key, label]) => <button key={key} type="button" aria-pressed={view === key} onClick={() => { setView(key); setPage(0) }} className={`rounded-lg px-4 py-2 text-sm font-medium ${view === key ? 'bg-brand text-white' : 'bg-slate-100 text-slate-600 hover:text-ink'}`}>{label}</button>)}
      </div>
      {error && plans.length > 0 && <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 p-3 text-sm text-red-700"><span>{error}</span><button type="button" className="btn-ghost" onClick={refresh}>Дахин ачаалах</button></div>}
      {loading ? <p role="status" className="text-sm text-slate-500">Төлөвлөгөө ачаалж байна…</p> : error && !plans.length ? <button type="button" className="btn-ghost" onClick={refresh}>Дахин ачаалах</button> : !tasksForView.length ? <p className="rounded-xl bg-slate-50 p-5 text-center text-sm text-slate-500">{view === 'important' ? 'Чухал гэж тэмдэглэсэн ажил алга.' : 'Харах төлөвлөгөө, ажил алга.'}</p> : view === 'important' ? <div className="grid gap-3 md:grid-cols-2">{pageTasks.map(task => <TaskRow key={task.id} task={task} onOpenJob={onOpenJob} />)}</div> : <div className="space-y-5">{grouped.map(([key, items]) => <section key={key} className="space-y-2"><h3 className="border-b border-divider pb-2 font-semibold">{view === 'day' ? dayName(key === 'no-date' ? '' : key) : key}<span className="ml-2 text-sm font-normal text-slate-500">{items.length} ажил</span></h3><div className="grid gap-3 md:grid-cols-2">{items.map(task => <TaskRow key={task.id} task={task} onOpenJob={onOpenJob} />)}</div></section>)}</div>}
      {!loading && tasksForView.length > 2 && <nav aria-label="Ажлын хуудаслалт" className="flex flex-wrap items-center justify-between gap-2 border-t border-divider pt-3"><button type="button" className="btn-ghost" disabled={currentPage === 0} onClick={() => setPage(currentPage - 1)}>Өмнөх 2 ажил</button><span role="status" className="text-sm text-slate-500">{currentPage * 2 + 1}–{Math.min(currentPage * 2 + pageTasks.length, tasksForView.length)} / {tasksForView.length} ажил</span><button type="button" className="btn-ghost" disabled={currentPage >= pageCount - 1} onClick={() => setPage(currentPage + 1)}>Дараагийн 2 ажил</button></nav>}
    </section>
  </div>
}

function TaskRow({ task, onOpenJob }) {
  return <article className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-divider p-3"><div className="min-w-0"><button type="button" className="text-left font-medium text-brand hover:underline" onClick={() => onOpenJob(task)}>{task.title}</button><p className="mt-1 text-xs text-slate-500">{task.planTitle} · {task.departmentName || 'Ангилалгүй'} · {task.assignedToName || 'Хариуцах хүн томилоогүй'}{task.due ? ` · ${task.due}` : ''}</p>{task.desc && <p className="mt-2 whitespace-pre-wrap text-sm text-slate-600">{task.desc}</p>}</div><div className="flex shrink-0 items-center gap-2"><span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs">{statusName(task.status)}</span>{task.isImportant && <span className="rounded-full bg-amber-100 px-2.5 py-1 text-xs font-semibold text-amber-800">Чухал</span>}</div></article>
}
