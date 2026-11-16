import { useEffect, useMemo, useState } from 'react'
import { Badge, Icon } from '../ui/index.jsx'
import useAsyncAction from '../../hooks/useAsyncAction.js'
import { isOverdue } from '../../utils/dashboard.js'
import CancelJobAction from './CancelJobAction.jsx'

/* ─── Тогтмолууд ─────────────────────────────────── */
const FILTERS = [
  { value: 'all', label: 'Бүгд' },
  { value: 'new', label: 'Шинэ' },
  { value: 'progress', label: 'Хийгдэж байна' },
  { value: 'done', label: 'Дууссан' },
  { value: 'overdue', label: 'Хугацаа хэтэрсэн' },
  { value: 'cancelled', label: 'Цуцлагдсан' },
]

const PAGE_SIZES = [10, 20, 50]
const EMPTY_FILTERS = { q: '', from: '', to: '', status: 'all' }

/* ─── Туслах ────────────────────────────────────── */
const toDateOnly = (v) => String(v ?? '').slice(0, 10)

function matchesQuery(task, query) {
  if (!query) return true
  const haystack = `${task.code ?? ''} ${task.title ?? ''} ${task.desc ?? ''}`.toLowerCase()
  return haystack.includes(query)
}

function matchesDateRange(created, from, to) {
  if (from && created < from) return false
  if (to && created > to) return false
  return true
}

/* ─── Дэд: Хайлт + огноо ───────────────────────── */
function FilterBar({ filters, onChange, onReset, hasActive }) {
  const set = (k) => (e) => onChange({ ...filters, [k]: e.target.value })

  return (
    <div className="card grid gap-4 border-divider bg-white sm:grid-cols-2 sm:items-end sm:p-5 xl:grid-cols-[minmax(0,1fr)_180px_180px]">
      <label className="block min-w-0 text-xs font-medium text-slate-500 sm:col-span-2 xl:col-span-1">
        Ажил хайх
        <div className="relative mt-1.5">
          <span aria-hidden className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className="h-4 w-4">
              <circle cx="11" cy="11" r="8" />
              <path d="m21 21-4.35-4.35" />
            </svg>
          </span>
          <input
            type="search"
            className="input has-leading-icon"
            placeholder="Код, нэр эсвэл тайлбар"
            value={filters.q}
            onChange={set('q')}
          />
        </div>
      </label>

      <label className="block text-xs font-medium text-slate-500">
        Бүртгэсэн: эхлэх
        <input
          className="input mt-1.5"
          type="date"
          value={filters.from}
          onChange={set('from')}
          max={filters.to || undefined}
        />
      </label>

      <label className="block text-xs font-medium text-slate-500">
        Бүртгэсэн: дуусах
        <input
          className="input mt-1.5"
          type="date"
          value={filters.to}
          onChange={set('to')}
          min={filters.from || undefined}
        />
      </label>

      {hasActive && (
        <button
          type="button"
          onClick={onReset}
          className="sm:col-span-2 xl:col-span-3 justify-self-start text-xs font-semibold text-brand hover:underline focus-visible:underline"
        >
          Шүүлтийг цэвэрлэх
        </button>
      )}
    </div>
  )
}

/* ─── Дэд: Төлөвийн шүүлт ──────────────────────── */
function StatusFilter({ value, counts, onChange }) {
  return (
    <div
      role="group"
      aria-label="Төлөвөөр шүүх"
      className="flex gap-1 overflow-x-auto rounded-xl border border-divider bg-white p-1.5 shadow-sm"
    >
      {FILTERS.map(({ value: v, label }) => {
        const active = value === v
        return (
          <button
            key={v}
            type="button"
            aria-pressed={active}
            onClick={() => onChange(v)}
            className={`flex min-h-10 shrink-0 items-center gap-1.5 rounded-lg px-3.5 text-xs font-semibold outline-none transition-colors duration-150 focus-visible:ring-2 focus-visible:ring-brand/40 ${
              active
                ? 'bg-brand text-white shadow-sm'
                : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            {label}
            <span className={`tabular-nums ${active ? 'text-blue-100' : 'text-slate-400'}`}>
              {counts[v]}
            </span>
          </button>
        )
      })}
    </div>
  )
}

/* ─── Дэд: Хоосон төлөв ────────────────────────── */
function EmptyState({ onReset, hasFilter }) {
  return (
    <div className="card flex flex-col items-center gap-2 py-10 text-center">
      <span aria-hidden className="grid h-12 w-12 place-items-center rounded-2xl bg-slate-100 text-slate-400">
        <Icon n="tasks" c="h-5 w-5" />
      </span>
      <p className="font-medium text-slate-700">
        {hasFilter ? 'Ажил олдсонгүй' : 'Ажил байхгүй'}
      </p>
      <p className="text-sm text-slate-500">
        {hasFilter ? 'Хайлтын үг эсвэл шүүлтээ өөрчлөөд үзээрэй.' : 'Шинэ ажил үүсгэхэд энд харагдана.'}
      </p>
      {hasFilter && (
        <button type="button" onClick={onReset} className="btn-ghost btn-sm mt-1">
          Шүүлтийг цэвэрлэх
        </button>
      )}
    </div>
  )
}

/* ─── Дэд: Хүснэгтийн толгой ──────────────────── */
function TableHeader() {
  return (
    <div className="hidden grid-cols-[minmax(0,1fr)_170px_150px_110px_110px] gap-3 border-b border-divider bg-slate-50/90 px-5 py-3 text-[11px] font-semibold uppercase tracking-wide text-slate-500 xl:grid">
      <span>Ажил</span>
      <span>Хариуцсан ажилтан</span>
      <span>Хариуцах нэгж</span>
      <span>Бүртгэсэн</span>
      <span>Төлөв</span>
    </div>
  )
}

/* ─── Дэд: Хүснэгтийн мөр ──────────────────────── */
function TableRow({ task, onOpen, canAccept, onAccept, onCancel }) {
  const action = useAsyncAction()
  const assigneeName = task.assignedToName?.trim() || ((task.assignedTo ?? task.assignee) ? 'Нэр бүртгээгүй' : 'Томилоогүй')
  const dept = task.departmentName || task.department?.name || '—'
  const created = toDateOnly(task.created) || '—'
  const due = toDateOnly(task.due)

  return (
    <li className="border-b border-divider last:border-0">
      <div className="flex flex-wrap items-center gap-2 px-4 py-2 md:px-5">
        <button
          type="button"
          onClick={() => onOpen(task)}
          aria-label={`${task.title} — дэлгэрэнгүй`}
          className="group grid min-w-0 flex-1 grid-cols-1 gap-2 py-2 text-left outline-none transition-colors hover:bg-blue-50/60 focus-visible:relative focus-visible:z-[1] focus-visible:bg-blue-50 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-brand/40 xl:grid-cols-[minmax(0,1fr)_170px_150px_110px_110px] md:items-center md:gap-3"
        >
        <span className="min-w-0">
          <span className="mb-0.5 flex items-center gap-2 text-[11px] font-medium uppercase tracking-wide text-slate-400">
            <span className="font-mono">{task.code || '—'}</span>
            {task.isPublic && <span className="badge badge-brand">Бүх нийтийн ажил</span>}
            {task.confirmed && (
              <span className="badge badge-success inline-flex">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" className="h-3 w-3" aria-hidden="true">
                  <path d="M20 6 9 17l-5-5" />
                </svg>
                Баталгаажсан
              </span>
            )}
          </span>

          <span className="block truncate font-semibold text-slate-800 group-hover:text-ink">
            {task.title}
          </span>

          {due && (
            <span className="mt-0.5 block text-xs text-slate-500">
              Дуусах: <time dateTime={due}>{due}</time>
            </span>
          )}
        </span>

        <span className="min-w-0 text-sm text-slate-600">
          <span className="text-xs text-slate-400 xl:sr-only">Хариуцсан ажилтан: </span>
          <span className="block truncate xl:inline" title={assigneeName}>{assigneeName}</span>
        </span>

        <span className="truncate text-sm text-slate-600">{dept}</span>

        <span className="text-xs text-slate-500 md:text-sm">
          {created}
          <span className="text-xs text-slate-400 xl:hidden">
            {' · '}
            {task.accepted ? 'Хүлээн авсан' : 'Хүлээн аваагүй'}
          </span>
        </span>

        <span>
          <Badge s={task.status} />
        </span>
        </button>
        {canAccept && (
          <button
            type="button"
            className="btn btn-sm shrink-0"
            disabled={action.busy}
            aria-busy={action.busy}
            onClick={() => action.run(() => onAccept(task))}
          >
            {action.busy ? 'Хүлээн авч байна…' : 'Ажил хүлээн авах'}
          </button>
        )}
        {onCancel && <CancelJobAction task={task} onCancel={onCancel} />}
      </div>
      {action.error && <p role="alert" className="px-5 pb-3 text-sm text-danger">{action.error}</p>}
    </li>
  )
}

/* ─── Дэд: Pagination ──────────────────────────── */
function Pagination({ page, pageCount, pageSize, total, onPage, onPageSize }) {
  const start = total === 0 ? 0 : (page - 1) * pageSize + 1
  const end = Math.min(page * pageSize, total)

  return (
    <nav
      aria-label="Хуудаслалт"
      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-divider bg-white px-3 py-2.5 shadow-sm"
    >
      <span className="text-xs tabular-nums text-slate-500">
        {start}–{end} / {total} ажил
      </span>

      <div className="flex items-center gap-2">
        <label className="flex items-center gap-2 text-xs text-slate-500">
          Хуудас бүрт
          <select
            className="input min-h-9 w-auto py-1 text-xs"
            value={pageSize}
            onChange={(e) => onPageSize(Number(e.target.value))}
          >
            {PAGE_SIZES.map((n) => (
              <option key={n} value={n}>{n}</option>
            ))}
          </select>
        </label>

        <button
          type="button"
          className="btn-ghost btn-sm"
          disabled={page <= 1}
          onClick={() => onPage(page - 1)}
          aria-label="Өмнөх хуудас"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="h-3.5 w-3.5" aria-hidden="true">
            <path d="m15 18-6-6 6-6" />
          </svg>
          <span className="hidden sm:inline">Өмнөх</span>
        </button>

        <span className="min-w-14 text-center text-xs font-medium tabular-nums text-slate-600">
          {page} / {pageCount}
        </span>

        <button
          type="button"
          className="btn-ghost btn-sm"
          disabled={page >= pageCount}
          onClick={() => onPage(page + 1)}
          aria-label="Дараах хуудас"
        >
          <span className="hidden sm:inline">Дараах</span>
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="h-3.5 w-3.5" aria-hidden="true">
            <path d="m9 18 6-6-6-6" />
          </svg>
        </button>
      </div>
    </nav>
  )
}

/* ─── Гол компонент ────────────────────────────── */
export default function JobTable({ tasks = [], onOpen, sortDirector, userId, userRole, onAccept, onCancel, initialStatus = 'all' }) {
  const [filters, setFilters] = useState(() => ({ ...EMPTY_FILTERS, status: initialStatus }))
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  const normalizedQuery = filters.q.trim().toLowerCase()

  /* ── Шүүлт + эрэмбэлэлт ─────────────────────── */
  const rows = useMemo(() => {
    const filtered = tasks.filter((t) => {
      if (!matchesQuery(t, normalizedQuery)) return false
      if (!matchesDateRange(toDateOnly(t.created), filters.from, filters.to)) return false
      if (filters.status === 'overdue' ? !isOverdue(t) : filters.status !== 'all' && t.status !== filters.status) return false
      return true
    })

    if (!sortDirector) return filtered

    return [...filtered].sort((a, b) => {
      // 1. Баталгаажаагүй нь түрүүлж
      if (a.confirmed !== b.confirmed) return a.confirmed ? 1 : -1
      // 2. "done" төлөвтэй нь сүүлд
      const aDone = a.status === 'done' ? 1 : 0
      const bDone = b.status === 'done' ? 1 : 0
      if (aDone !== bDone) return aDone - bDone
      // 3. Шинэ нь түрүүлж
      return String(b.created || '').localeCompare(String(a.created || ''))
    })
  }, [tasks, normalizedQuery, filters.from, filters.to, filters.status, sortDirector])

  /* ── Төлвийн тоо ────────────────────────────── */
  const counts = useMemo(() => {
    const c = { all: tasks.length, new: 0, progress: 0, done: 0, cancelled: 0, overdue: 0 }
    for (const t of tasks) {
      if (c[t.status] !== undefined) c[t.status]++
      if (isOverdue(t)) c.overdue++
    }
    return c
  }, [tasks])

  /* ── Pagination ─────────────────────────────── */
  const pageCount = Math.max(1, Math.ceil(rows.length / pageSize))

  // Шүүлт өөрчлөгдөхөд 1-р хуудас руу
  useEffect(() => {
    setPage(1)
  }, [normalizedQuery, filters.from, filters.to, filters.status])

  // Хуудас хэтэрсэн бол сүүлийн хуудас руу
  useEffect(() => {
    setPage((p) => Math.min(p, pageCount))
  }, [pageCount])

  const visibleRows = useMemo(
    () => rows.slice((page - 1) * pageSize, page * pageSize),
    [rows, page, pageSize],
  )

  const hasFilter =
    !!normalizedQuery || !!filters.from || !!filters.to || filters.status !== 'all'

  const resetFilters = () => setFilters(EMPTY_FILTERS)

  return (
    <div className="space-y-3">
      <FilterBar
        filters={filters}
        onChange={setFilters}
        onReset={resetFilters}
        hasActive={hasFilter}
      />

      <StatusFilter value={filters.status} counts={counts} onChange={(v) => setFilters((f) => ({ ...f, status: v }))} />

      <div className="flex flex-wrap items-center justify-between gap-2 px-1 text-xs text-slate-500">
        <span className="tabular-nums">
          Нийт <strong className="font-semibold text-slate-700">{tasks.length}</strong> ажил
          {hasFilter && (
            <>
              {' · '}шүүлтэд <strong className="font-semibold text-slate-700">{rows.length}</strong> таарлаа
            </>
          )}
        </span>
      </div>

      {rows.length === 0 ? (
        <EmptyState hasFilter={hasFilter} onReset={resetFilters} />
      ) : (
        <>
          <div className="overflow-hidden rounded-2xl border border-divider bg-white shadow-sm">
            <TableHeader />
            <ul>
              {visibleRows.map((t) => (
                <TableRow
                  key={t.id}
                  task={t}
                  onOpen={onOpen}
                  canAccept={
                    Boolean(onAccept)
                    && ['worker', 'supporter', 'admin'].includes(userRole)
                    && !t.accepted
                    && t.status === 'new'
                    && ((!t.assignedTo && !t.assignee)
                      || String(t.assignedTo ?? t.assignee) === String(userId))
                  }
                  onAccept={onAccept}
                  onCancel={['director', 'supporter'].includes(userRole) && !t.confirmed && ['new', 'progress'].includes(t.status) ? onCancel : undefined}
                />
              ))}
            </ul>
          </div>

          <Pagination
            page={page}
            pageCount={pageCount}
            pageSize={pageSize}
            total={rows.length}
            onPage={setPage}
            onPageSize={(n) => { setPageSize(n); setPage(1) }}
          />
        </>
      )}
    </div>
  )
}
