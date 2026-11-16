export const localDay = value => {
  if (!value) return ''
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(Date.parse(value))) return value
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
export const isOverdue = (task, now = new Date()) => !['done', 'cancelled'].includes(task.status) && !!localDay(task.due) && localDay(task.due) < localDay(now)
export function dashboardData(tasks, now = new Date()) {
  const slices = [
    { key: 'progress', label: 'Хийгдэж буй', color: '#2454f5', value: 0 },
    { key: 'done', label: 'Дууссан', color: '#1fc2ad', value: 0 },
    { key: 'overdue', label: 'Хугацаа хэтэрсэн', color: '#ffbd45', value: 0 },
    { key: 'new', label: 'Шинэ', color: '#a6b7ec', value: 0 },
    { key: 'cancelled', label: 'Цуцлагдсан', color: '#cbd5e1', value: 0 },
  ]
  tasks.forEach(task => {
    const key = isOverdue(task, now) ? 'overdue' : task.status
    const slice = slices.find(item => item.key === key) || slices[3]
    slice.value++
  })
  const days = Array.from({ length: 7 }, (_, index) => {
    const date = new Date(now)
    date.setDate(date.getDate() - 6 + index)
    const key = localDay(date)
    return { key, label: ['Ня', 'Да', 'Мя', 'Лх', 'Пү', 'Ба', 'Бя'][date.getDay()], created: tasks.filter(task => localDay(task.created) === key).length, completed: tasks.filter(task => task.status === 'done' && localDay(task.completedAt || task.finishedAt || task.doneAt || task.confirmedAt) === key).length }
  })
  return { slices, days, overdue: slices[2].value }
}
