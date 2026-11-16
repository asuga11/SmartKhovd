import { useEffect, useRef, useState } from 'react'
import { hasFeature } from '../../utils/workspaceFeatures.js'
import { REPORT_PERIODS, REPORT_STATUSES, reportPeriod, reportRange } from '../../utils/reportFilters.js'
import { reportExportService } from '../../services/reportExportService.js'
import useAsyncAction from '../../hooks/useAsyncAction.js'
import { Icon, Stat } from '../../components/ui/index.jsx'

export default function ReportExportPage({ workspace, me }) {
  const types = [['jobs', 'Ажлын тайлан', 'JOBS'], ['requests', 'Хүсэлтийн тайлан', 'REQUESTS']].filter(([, , feature]) => hasFeature(workspace?.moduleCodes, feature))
  const [type, setType] = useState(types[0]?.[0] || '')
  const [period, setPeriod] = useState('30days')
  const [dates, setDates] = useState(() => reportPeriod('30days'))
  const [status, setStatus] = useState('')
  const [preview, setPreview] = useState(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [retry, setRetry] = useState(0)
  const [success, setSuccess] = useState('')
  const generation = useRef(0)
  const action = useAsyncAction()
  const range = reportRange(dates.from, dates.to)
  const enabledType = types.some(([key]) => key === type)
  const filterKey = `${workspace?.id}:${type}:${dates.from}:${dates.to}:${status}`
  const result = preview?.key === filterKey ? preview.data : null

  useEffect(() => {
    const epoch = ++generation.current
    setPreview(null); setError(''); setSuccess(''); setLoading(false)
    if (range.error || !enabledType) return
    setLoading(true)
    const timer = setTimeout(() => {
      reportExportService.preview(type, dates.from, dates.to, status).then(data => {
        if (epoch === generation.current) setPreview({ key: filterKey, data })
      }).catch(err => { if (epoch === generation.current) setError(err.message || 'Тайланг ачаалж чадсангүй.') })
        .finally(() => { if (epoch === generation.current) setLoading(false) })
    }, 250)
    return () => { clearTimeout(timer); generation.current++ }
  }, [filterKey, enabledType, range.error, retry])

  if (!types.length) return <p className="card text-sm text-slate-500">Тайлан гаргах Ажил эсвэл Хүсэлт сервис идэвхгүй байна.</p>
  const statuses = REPORT_STATUSES[type] || []
  const manager = ['director', 'supporter'].includes(me?.role)
  const download = event => {
    event.preventDefault()
    if (range.error || !result?.total || loading) return
    const epoch = generation.current
    setSuccess('')
    action.run(async () => {
      await reportExportService.download(type, dates.from, dates.to, status)
      if (epoch === generation.current) setSuccess('CSV файл татаж эхэллээ. Excel-ээр нээж ашиглана уу.')
    })
  }

  return <div className="space-y-5">
    <section className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-divider bg-white px-4 py-3">
      <div><p className="mt-2 text-sm text-slate-500">Хугацаа, төлөвөө сонгож тайлангаа шалгаад Excel-д нээгдэх CSV файлаар татна.</p></div>
      <span className="rounded-xl bg-blue-50 px-3 py-2 text-sm font-medium text-brand">{workspace?.name || 'Миний байгууллага'}</span>
    </section>
    <form className="card space-y-4" onSubmit={download}>
      <fieldset disabled={action.busy} className="grid min-w-0 gap-4 lg:grid-cols-2">
        <legend className="sr-only">Тайлангийн шүүлт</legend>
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block text-sm font-medium">Тайлангийн төрөл<select className="input mt-1" value={type} onChange={event => { setType(event.target.value); setStatus('') }}>{types.map(([key, label]) => <option key={key} value={key}>{label}</option>)}</select></label>
          <label className="block text-sm font-medium">Төлөв<select className="input mt-1" value={status} onChange={event => setStatus(event.target.value)}><option value="">Бүх төлөв</option>{statuses.map(([key, label]) => <option key={key} value={key}>{label}</option>)}</select></label>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">{[['from', 'Эхлэх огноо'], ['to', 'Дуусах огноо']].map(([key, label]) => <label key={key} className="block text-sm font-medium">{label}<input className="input mt-1" type="date" required min="1000-01-01" max="9999-12-30" value={dates[key]} aria-invalid={!!range.error} aria-describedby="report-date-help" onChange={event => { setPeriod('custom'); setDates(current => ({ ...current, [key]: event.target.value })) }} /></label>)}</div>
        <div className="lg:col-span-2"><p className="mb-2 text-sm font-medium">Хугацаа сонгох</p><div className="flex flex-wrap gap-2">{REPORT_PERIODS.map(([key, label]) => <button type="button" key={key} aria-pressed={period === key} onClick={() => { setPeriod(key); setDates(reportPeriod(key)) }} className={`rounded-lg border px-3 py-2 text-sm transition-colors ${period === key ? 'border-brand bg-blue-50 font-semibold text-brand' : 'border-divider text-slate-600 hover:bg-slate-50'}`}>{label}</button>)}</div></div>
      </fieldset>
      <p id="report-date-help" className={`text-sm ${range.error ? 'text-red-700' : 'text-slate-500'}`} role={range.error ? 'alert' : undefined}>{range.error || `${range.days} хоног · Бүртгэсэн огноогоор хоёр захын өдрийг багтааж шүүнэ.`}</p>
      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-divider pt-4"><p className="text-sm text-slate-500">{manager ? 'Өөрийн байгууллагын мэдээлэл.' : 'Өөрт хамаарах ажил, өөрийн илгээсэн хүсэлт.'} Нэг тайлан 10,000 мөр хүртэл.</p><button type="submit" className="btn" disabled={action.busy || loading || !!range.error || !result?.total}><Icon n="dl" size="sm" />{action.busy ? 'Файл бэлтгэж байна…' : result?.total ? `CSV татах (${result.total} мөр)` : 'CSV татах'}</button></div>
      {action.error && <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-700">{action.error}</p>}
      {success && <p role="status" className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-700">{success}</p>}
    </form>
    {loading && <p role="status" className="card text-sm text-slate-500">Тайлангийн мэдээлэл бэлтгэж байна…</p>}
    {error && <div role="alert" className="card text-sm text-red-700"><p>{error}</p><button type="button" className="btn-ghost mt-3" onClick={() => setRetry(value => value + 1)}>Дахин ачаалах</button></div>}
    {result && !loading && <>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4"><Stat label="Нийт бүртгэл" value={result.total} sub={`${range.days} хоногийн тайлан`} icon="tasks" tone="primary" />{statuses.filter(([key]) => result.statusCounts[key] > 0).map(([key, label]) => <Stat key={key} label={label} value={result.statusCounts[key]} sub={result.total ? `${Math.round(result.statusCounts[key] / result.total * 100)}%` : '0%'} tone={key === 'DONE' || key === 'ACCEPTED' ? 'teal' : 'blue'} />)}</div>
      <section className="card min-w-0 space-y-4"><div className="flex flex-wrap items-center justify-between gap-2"><h3 className="font-semibold text-ink">Тайлангийн урьдчилсан харагдац</h3><span className="text-sm text-slate-500">{result.rows.length} / {result.total} мөр</span></div>
        {result.total ? <><p className="text-sm text-slate-500">Эхний 20 мөрийг харуулж байна. CSV файлд шүүлтэд тохирсон бүх мөр орно.</p><div className="overflow-x-auto rounded-xl border border-divider"><table className="w-full text-left text-sm"><caption className="sr-only">Сонгосон хугацааны {types.find(([key]) => key === type)?.[1]}</caption><thead className="bg-slate-50 text-slate-600"><tr>{result.headings.map((heading, index) => <th key={index} scope="col" className="whitespace-nowrap px-4 py-3 font-semibold">{heading}</th>)}</tr></thead><tbody className="divide-y divide-slate-100">{result.rows.map((row, index) => <tr key={index} className="hover:bg-slate-50">{row.map((value, column) => <td key={column} className={`px-4 py-3 ${column === 1 ? 'min-w-48 max-w-sm break-words font-medium text-ink' : 'whitespace-nowrap text-slate-600'}`}>{value || '—'}</td>)}</tr>)}</tbody></table></div></> : <div role="status" className="py-8 text-center"><p className="font-medium text-slate-700">Сонгосон нөхцөлд бүртгэл олдсонгүй.</p><p className="mt-2 text-sm text-slate-500">Огнооны хүрээг өөрчлөх эсвэл бүх төлөвийг сонгоно уу.</p></div>}
      </section>
    </>}
  </div>
}


