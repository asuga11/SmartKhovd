import { localDay } from './dashboard.js'

export const REPORT_STATUSES = {
  jobs: [['NEW', 'Шинэ'], ['ACCEPTED', 'Хүлээн авсан'], ['IN_PROGRESS', 'Хийгдэж буй'], ['DONE', 'Дууссан'], ['CANCELLED', 'Цуцалсан']],
  requests: [['NEW', 'Хүлээгдэж буй'], ['ACCEPTED', 'Зөвшөөрсөн'], ['REJECTED', 'Татгалзсан']],
}
export const REPORT_PERIODS = [['today', 'Өнөөдөр'], ['7days', 'Сүүлийн 7 хоног'], ['30days', 'Сүүлийн 30 хоног'], ['month', 'Энэ сар'], ['previousMonth', 'Өмнөх сар'], ['year', 'Энэ жил']]

export function reportPeriod(key, now = new Date()) {
  const from = new Date(now), to = new Date(now)
  if (key === '7days') from.setDate(from.getDate() - 6)
  else if (key === '30days') from.setDate(from.getDate() - 29)
  else if (key === 'month') from.setDate(1)
  else if (key === 'previousMonth') { from.setDate(1); from.setMonth(from.getMonth() - 1); to.setDate(0) }
  else if (key === 'year') from.setMonth(0, 1)
  return { from: localDay(from), to: localDay(to) }
}

export function reportRange(from, to) {
  const parse = value => {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return NaN
    const stamp = Date.parse(`${value}T00:00:00Z`)
    return Number.isFinite(stamp) && new Date(stamp).toISOString().slice(0, 10) === value ? stamp : NaN
  }
  const start = parse(from), end = parse(to)
  if (!Number.isFinite(start) || !Number.isFinite(end)) return { days: 0, error: 'Эхлэх болон дуусах огноогоо зөв оруулна уу.' }
  if (from < '1000-01-01' || to > '9999-12-30') return { days: 0, error: 'Огноо 1000-01-01–9999-12-30 хүрээнд байна.' }
  const days = (end - start) / 86400000 + 1
  if (days < 1) return { days, error: 'Дуусах огноо эхлэх огнооноос өмнө байна.' }
  if (days > 366) return { days, error: 'Нэг тайлан 366 хоногоос хэтрэхгүй. Огнооны хүрээг багасгана уу.' }
  return { days, error: '' }
}
