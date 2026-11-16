import { useMemo, useState } from 'react'
import { Avatar, Badge, Icon, Stat as Metric } from '../../components/ui/index.jsx'
import { dashboardData, isOverdue } from '../../utils/dashboard.js'

const formatDate = value => {
  const date = value ? new Date(value) : null
  return date && !Number.isNaN(date.getTime()) ? date.toLocaleDateString('mn-MN', { month: '2-digit', day: '2-digit' }) : '—'
}
function Empty({ text = 'Одоогоор ажил алга', detail = 'Шинэ мэдээлэл бүртгэгдэхэд энд харагдана.' }) {
  return <div className="dashboard-empty"><span><Icon n="tasks" /></span><strong>{text}</strong><p>{detail}</p></div>
}
function ActivityChart({ days }) {
  const max = Math.max(4, ...days.flatMap(day => [day.created, day.completed]))
  const ceiling = Math.ceil(max / 4) * 4
  return <div className="activity-chart">
    <div className="chart-y" aria-hidden="true">{[4, 3, 2, 1, 0].map(i => <span key={i}>{ceiling * i / 4}</span>)}</div>
    <div className="chart-plot"><div className="chart-grid" aria-hidden="true">{[0, 1, 2, 3, 4].map(i => <i key={i} />)}</div><div className="chart-bars">{days.map(day => <div className="chart-day" key={day.key}><div className="chart-pair"><div className="chart-bar created" style={{ height: `${day.created / ceiling * 100}%` }} title={`${day.key}: ${day.created} бүртгэсэн`} /><div className="chart-bar completed" style={{ height: `${day.completed / ceiling * 100}%` }} title={`${day.key}: ${day.completed} дууссан`} /></div><span>{day.label}</span></div>)}</div></div>
    <table className="sr-only"><caption>Сүүлийн 7 хоногийн ажил</caption><thead><tr><th>Огноо</th><th>Бүртгэсэн</th><th>Дууссан</th></tr></thead><tbody>{days.map(day => <tr key={day.key}><td>{day.key}</td><td>{day.created}</td><td>{day.completed}</td></tr>)}</tbody></table>
  </div>
}
export default function DashboardPage({ me, tasks = [], requests = [], go, onOpen, onFilterTasks, readOnlyJobs = false, readOnlyRequests = false }) {
  const [search, setSearch] = useState('')
  const manager = ['director', 'admin'].includes(me?.role)
  const canSeeAllJobs = ['director', 'supporter', 'admin'].includes(me?.role)
  const mine = useMemo(() => canSeeAllJobs ? tasks : tasks.filter(task => String(task.assignee ?? task.assignedTo ?? '') === String(me?.id ?? '')), [canSeeAllJobs, tasks, me?.id])
  const { slices, days, overdue } = dashboardData(mine)
  const done = mine.filter(task => task.status === 'done').length
  const progress = mine.filter(task => task.status === 'progress').length
  const cancelled = mine.filter(task => task.status === 'cancelled')
  const pending = requests.filter(request => !request.approved && !request.rejected)
  const recent = [...mine].filter(task => `${task.title} ${task.assignedToName || ''} ${task.code || ''}`.toLocaleLowerCase().includes(search.trim().toLocaleLowerCase())).sort((a, b) => String(b.created || '').localeCompare(String(a.created || ''))).slice(0, 5)
  const awaiting = manager ? mine.filter(task => task.status === 'done' && !task.confirmed) : []
  let offset = 0
  const segments = slices.filter(slice => slice.value).map(slice => {
    const start = offset
    offset += slice.value / mine.length * 100
    return `${slice.color} ${start}% ${offset}%`
  })
  const openTask = task => { if (!readOnlyJobs) { if (onOpen) onOpen(task); else go('tasks') } }
  const filterTasks = status => onFilterTasks ? onFilterTasks(status) : go('tasks')
  return <div className="dashboard">
    {!readOnlyJobs && <div className="dashboard-metrics">
      <Metric label="Нийт ажил" value={mine.length} sub="Бүх бүртгэлтэй ажил" icon="tasks" tone="primary" onClick={readOnlyJobs ? undefined : () => filterTasks('all')} />
      <Metric label="Хийгдэж буй" value={progress} sub="Идэвхтэй ажлууд" icon="play" tone="blue" onClick={readOnlyJobs ? undefined : () => filterTasks('progress')} />
      <Metric label="Дууссан" value={done} sub={`${mine.length ? Math.round(done / mine.length * 100) : 0}% гүйцэтгэлтэй`} icon="check" tone="teal" onClick={readOnlyJobs ? undefined : () => filterTasks('done')} />
      <Metric label="Хугацаа хэтэрсэн" value={overdue} sub="Анхаарал шаардлагатай" icon="alert" tone="amber" onClick={readOnlyJobs ? undefined : () => filterTasks('overdue')} />
      <Metric label="Цуцлагдсан" value={cancelled.length} sub="Цуцалсан ажлуудыг харах" icon="close" tone="neutral" onClick={() => filterTasks('cancelled')} />
    </div>}
    {!readOnlyJobs && awaiting.length > 0 && <section className="dashboard-confirm"><Icon n="check" /><div><strong>{awaiting.length} ажил баталгаажуулалт хүлээж байна</strong><p>Дууссан ажлын гүйцэтгэлийг шалгана уу.</p></div><button type="button" onClick={() => openTask(awaiting[0])}>Шалгах →</button></section>}
    {readOnlyJobs && readOnlyRequests && <p role="status" className="card text-sm text-slate-500">Харуулах тайлангийн мэдээлэл алга.</p>}
    <div className="dashboard-grid">
      {!readOnlyJobs && <section className="dashboard-panel"><div className="dashboard-panel-heading"><div><h2>Долоо хоногийн гүйцэтгэл</h2><p>Сүүлийн 7 хоногийн бүртгэл</p></div><div className="chart-legend"><span><i className="blue" />Бүртгэсэн</span><span><i className="teal" />Дууссан</span></div></div><ActivityChart days={days} /><p className="chart-note">Дууссан эсвэл баталгаажсан огноотой ажлыг графикт тооцно.</p></section>}
      {!readOnlyJobs && <section className="dashboard-panel"><div className="dashboard-panel-heading"><h2>Ажлын төлөв</h2><Icon n="tasks" size="sm" /></div><div className="status-chart"><div className="status-donut" style={{ background: mine.length ? `conic-gradient(${segments.join(',')})` : '#edf1fa' }} aria-hidden="true"><div><strong>{mine.length}</strong><span>ажил</span></div></div><ul className="status-legend">{slices.filter(slice => slice.value || ['progress', 'done', 'overdue', 'cancelled'].includes(slice.key)).map(slice => <li key={slice.key}><i style={{ background: slice.color }} /><span>{slice.label}</span><strong>{slice.value}<small>{mine.length ? ` (${Math.round(slice.value / mine.length * 100)}%)` : ''}</small></strong></li>)}</ul></div></section>}
      {!readOnlyJobs && <section className="dashboard-panel dashboard-recent"><div className="dashboard-panel-heading"><h2>Сүүлийн ажлууд</h2>{!readOnlyJobs && <button type="button" className="dashboard-text-button" onClick={() => go('tasks')}>Бүгдийг харах →</button>}</div><label className="dashboard-task-search"><Icon n="search" size="sm" /><input aria-label="Сүүлийн ажлуудаас хайх" placeholder="Ажлын нэр, кодоор хайх..." value={search} onChange={event => setSearch(event.target.value)} /></label>{recent.length ? <div className="dashboard-table-wrap"><table className="dashboard-table"><thead><tr><th>Ажлын нэр</th><th>Хариуцагч</th><th>Хугацаа</th><th>Төлөв</th></tr></thead><tbody>{recent.map(task => <tr key={task.id} className="cursor-pointer focus-within:bg-blue-50" onClick={() => openTask(task)}><td><button type="button" disabled={readOnlyJobs} aria-label={`${task.title} — дэлгэрэнгүй`} onClick={event => { event.stopPropagation(); openTask(task) }} className="dashboard-task-title"><Icon n="tasks" size="sm" /><span>{task.title}<small>{task.code}</small></span></button></td><td data-label="Хариуцагч"><span className="dashboard-assignee"><Avatar u={{ fullName: task.assignedToName || (String(task.assignee) === String(me?.id) ? me.fullName || me.name : 'Оноогоогүй') }} size="xs" /><span>{task.assignedToName || (String(task.assignee) === String(me?.id) ? me.fullName || me.name : 'Оноогоогүй')}</span></span></td><td data-label="Хугацаа"><span className={isOverdue(task) ? 'text-warning' : ''}>{formatDate(task.due)}</span></td><td data-label="Төлөв">{isOverdue(task) ? <span className="badge badge-warning">Хугацаа хэтэрсэн</span> : <Badge s={task.status} />}</td></tr>)}</tbody></table></div> : <Empty text={search ? 'Хайлттай тохирох ажил алга' : 'Одоогоор ажил алга'} />}</section>}
      {!readOnlyRequests && <section className="dashboard-panel"><div className="dashboard-panel-heading"><h2>Шинэ хүсэлтүүд</h2>{!readOnlyRequests && ['director', 'supporter'].includes(me?.role) && <button type="button" className="dashboard-text-button" onClick={() => go('req')}>Бүгд →</button>}</div>{pending.length ? <ul className="dashboard-requests">{[...pending].sort((a, b) => String(b.date || '').localeCompare(String(a.date || ''))).slice(0, 4).map((request, index) => <li key={request.id}><span className={`request-icon tone-${index % 3}`}><Icon n="req" /></span><div><strong>{request.title}</strong><p>{[request.requesterName, request.departmentName].filter(Boolean).join(' · ') || 'Хариу хүлээж байна'}</p></div><time>{formatDate(request.date)}</time></li>)}</ul> : <Empty text="Шинэ хүсэлт алга" detail="Хариу хүлээж буй хүсэлтүүд энд харагдана." />}</section>}
    </div>
  </div>
}



