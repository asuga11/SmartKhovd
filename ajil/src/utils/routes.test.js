import { test } from 'node:test'
import assert from 'node:assert/strict'
import { isAppRoute, parseRoute } from './routes.js'
import { localDateInput } from './dates.js'

test('task links and navigation sections are parsed consistently', () => {
  assert.deepEqual(parseRoute('#tasks/12'), { tab: 'tasks', jobId: '12' })
  assert.deepEqual(parseRoute('#tasks/%31'), { tab: 'tasks', jobId: '1' })
  assert.deepEqual(parseRoute('#members'), { tab: 'members', jobId: null })
  assert.deepEqual(parseRoute(''), { tab: 'home', jobId: null })
})

test('admin and ERP entry points have separate routes while old task links still work', () => {
  assert.deepEqual(parseRoute('#admin/login'), { tab: 'admin-login', jobId: null })
  assert.deepEqual(parseRoute('#admin/users'), { tab: 'admin-users', jobId: null })
  assert.deepEqual(parseRoute('#admin/admins'), { tab: 'admin-users', jobId: null })
  assert.deepEqual(parseRoute('#erp/tasks/12'), { tab: 'tasks', jobId: '12' })
  assert.deepEqual(parseRoute('#erp/workspaces'), { tab: 'admin-workspaces', jobId: null })
  assert.deepEqual(parseRoute('#workspaces'), { tab: 'admin-workspaces', jobId: null })
  assert.deepEqual(parseRoute('#admin/workspaces'), { tab: 'admin-workspaces', jobId: null })
  assert.deepEqual(parseRoute('#admin/tasks/12'), { tab: 'admin-home', jobId: null })
})

test('public homepage anchors stay on the page while legacy ERP links open the app', () => {
  for (const hash of ['#erp/login', '#admin/login', '#/erp/tasks/12', '#tasks/12', '#workspaces']) {
    assert.equal(isAppRoute(hash), true, hash)
  }
  for (const hash of ['', '#features', '#unknown']) {
    assert.equal(isAppRoute(hash), false, hash)
  }
})

test('malformed or path-like task links never become API paths', () => {
  for (const hash of ['#tasks/%', '#tasks/..', '#tasks/-1', '#tasks/auth', '#tasks/0']) {
    assert.deepEqual(parseRoute(hash), { tab: 'tasks', jobId: null })
  }
  assert.deepEqual(parseRoute('#unknown'), { tab: 'home', jobId: null })
})

test('meeting QR links preserve the workspace, meeting and token for check-in', () => {
  const token = '84cbb7d7-7d38-4f58-97bb-7f80cc0837b9'
  assert.deepEqual(parseRoute(`#erp/meetings/12/34/${token}`), {
    tab: 'meetings', jobId: null, meetingScan: { workspaceId: '12', meetingId: '34', token },
  })
  for (const hash of [`#erp/meetings/12/../${token}`, '#erp/meetings/12/34/invalid', `#erp/meetings/12/34/${token}/extra`]) {
    assert.equal(parseRoute(hash).meetingScan, undefined)
  }
})

test('date inputs use local calendar dates around midnight', () => {
  assert.equal(localDateInput(new Date(2026, 10, 4, 0, 1)), '2026-11-04')
  assert.equal(localDateInput(new Date(2026, 0, 1, 23, 59)), '2026-01-01')
  assert.equal(localDateInput(new Date('invalid')), '')
})
