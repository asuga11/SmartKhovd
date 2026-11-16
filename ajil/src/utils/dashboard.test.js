import test from 'node:test'
import assert from 'node:assert/strict'
import { dashboardData, isOverdue } from './dashboard.js'
const now = new Date(2026, 10, 6, 12)
test('overdue excludes finished and cancelled tasks and includes only past due days', () => {
  assert.equal(isOverdue({ status: 'progress', due: '2026-11-05' }, now), true)
  for (const task of [{ status: 'done', due: '2026-11-01' }, { status: 'cancelled', due: '2026-11-01' }, { status: 'new', due: '2026-11-06' }, { status: 'new', due: 'invalid' }]) assert.equal(isOverdue(task, now), false)
})
test('status slices partition tasks without counting overdue tasks twice', () => {
  const tasks = [{ status: 'progress', due: '2026-11-01' }, { status: 'progress' }, { status: 'done' }, { status: 'new' }, { status: 'cancelled' }]
  const data = dashboardData(tasks, now)
  assert.equal(data.slices.reduce((sum, slice) => sum + slice.value, 0), tasks.length)
  assert.equal(data.slices[0].value, 1)
  assert.equal(data.overdue, 1)
})
test('weekly chart uses actual creation and completion timestamps', () => {
  const data = dashboardData([{ status: 'done', created: '2026-11-04T12:00:00', confirmedAt: '2026-11-06T10:00:00' }, { status: 'done', created: '2026-10-01' }], now)
  assert.equal(data.days.length, 7)
  assert.equal(data.days[4].created, 1)
  assert.equal(data.days[6].completed, 1)
  assert.equal(data.days.reduce((sum, day) => sum + day.completed, 0), 1)
})
