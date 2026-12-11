import { test } from 'node:test'
import assert from 'node:assert/strict'
import { navFor, isPlatformAccount, visibleNavigation, entryTabFor, canUseMembersPage } from './navigation.js'

test('platform admin has an independent menu without customer ERP sections', () => {
  const keys = navFor('admin', 'PLATFORM_ADMIN', true, 'ORGANIZATION').map(item => item[0])
  assert.equal(keys.includes('admin-users'), true)
  assert.equal(keys.includes('admin-admins'), false)
  assert.equal(keys.includes('members'), false)
  assert.equal(keys.includes('organization-departments'), false)
  for (const key of ['home', 'tasks', 'req', 'hist', 'workspaces', 'organization-overview', 'catalog']) assert.equal(keys.includes(key), false)
})

test('club leadership and members cannot display workspace controls even with a stale admin menu', () => {
  const stale = [['admin-workspaces', 'Workspaces', 'tasks'], ['workspaces', 'Workspaces', 'tasks'], ['catalog', 'Нэгжүүд', 'tasks'], ['organization-departments', 'Хэлтсүүд', 'tasks']]
  for (const user of [
    { role: 'director', apiRole: 'DIRECTOR', membershipRole: 'CLUB_OWNER' },
    { role: 'worker', apiRole: 'WORKER', membershipRole: 'CLUB_ADMIN' },
    { role: 'worker', apiRole: 'MEMBER', membershipRole: 'CLUB_MEMBER' },
    { role: 'CLUB_ADMIN' },
    { role: 'admin', apiRole: 'WORKER' },
  ]) {
    assert.equal(isPlatformAccount(user), false)
    assert.deepEqual(visibleNavigation(user, stale).map(item => item[0]), ['organization-departments'])
  }
  const admin = { role: 'admin', apiRole: 'ADMIN' }
  assert.equal(isPlatformAccount(admin), true)
  assert.deepEqual(visibleNavigation(admin, stale), stale)
})

test('non-admin management uses Members instead of Users', () => {
  for (const [role, membershipRole] of [['director', 'ORG_MEMBER'], ['worker', 'ORG_ADMIN']]) {
    const keys = navFor(role, membershipRole).map(item => item[0])
    assert.equal(keys.includes('members'), true)
    assert.equal(keys.includes('users'), false)
  }
  assert.equal(navFor('worker', 'ORG_MEMBER').some(item => item[0] === 'members'), false)
})

test('MembersPage accepts organization and club leadership independently of their worker account role', () => {
  const user = { role: 'worker', apiRole: 'WORKER' }
  for (const [type, prefix] of [['ORGANIZATION', 'ORG'], ['CLUB', 'CLUB']]) {
    for (const membership of [`${prefix}_OWNER`, `${prefix}_ADMIN`]) {
      const workspace = { id: 1, type, role: membership, workRole: 'WORKER', moduleCodes: ['MEMBERS'] }
      assert.equal(canUseMembersPage(user, workspace), true)
      assert.equal(navFor(user.role, membership, false, type, workspace.moduleCodes).some(([key]) => key === 'members'), true)
    }
    const member = { id: 1, type, role: `${prefix}_MEMBER`, workRole: 'WORKER', moduleCodes: ['MEMBERS'] }
    assert.equal(canUseMembersPage(user, member), false)
    assert.equal(canUseMembersPage({ role: 'director' }, member), false)
    assert.equal(canUseMembersPage(user, { ...member, workRole: 'DIRECTOR' }), true)
    assert.equal(canUseMembersPage(user, { ...member, role: `${prefix}_ADMIN`, moduleCodes: [] }), false)
    assert.equal(canUseMembersPage({ role: 'admin', apiRole: 'ADMIN' }, { ...member, role: `${prefix}_ADMIN` }), false)
  }
})

test('notifications and exports follow their source services and remain outside the admin interface', () => {
  const keys = codes => navFor('worker', 'ORG_MEMBER', false, 'ORGANIZATION', codes).map(item => item[0])
  assert.equal(keys(['JOBS']).includes('notifications'), true)
  assert.equal(keys(['REQUESTS']).includes('notifications'), true)
  assert.equal(keys(['REPORTS']).includes('notifications'), false)
  assert.equal(keys(['REPORTS']).includes('reports'), true)
  assert.equal(keys(['JOBS']).includes('reports'), false)
  assert.equal(navFor('admin').some(([key]) => ['notifications', 'reports'].includes(key)), false)
})

test('organization oversight is available to organization managers and absent for ordinary members and clubs', () => {
  for (const [role, membershipRole] of [['director', 'ORG_MEMBER'], ['worker', 'ORG_ADMIN'], ['worker', 'ORG_OWNER']]) {
    assert.equal(navFor(role, membershipRole, role === 'admin', 'ORGANIZATION').some(item => item[0] === 'organization-overview'), true)
  }
  assert.equal(navFor('worker', 'ORG_MEMBER', false, 'ORGANIZATION').some(item => item[0] === 'organization-overview'), false)
  assert.equal(navFor('director', 'CLUB_OWNER', false, 'CLUB').some(item => item[0] === 'organization-overview'), false)
})

test('work plans are shown only to work roles allowed to create jobs', () => {
  for (const role of ['director', 'supporter']) {
    assert.equal(navFor(role, 'ORG_MEMBER', false, 'ORGANIZATION', ['JOBS']).some(([key]) => key === 'work-plans'), true)
  }
  for (const [role, membership] of [['worker', 'ORG_OWNER'], ['worker', 'ORG_ADMIN'], ['moderator', 'CLUB_OWNER']]) {
    assert.equal(navFor(role, membership, false, 'ORGANIZATION', ['JOBS']).some(([key]) => key === 'work-plans'), false)
  }
  assert.equal(navFor('director', 'ORG_MEMBER', false, 'ORGANIZATION', ['REQUESTS']).some(([key]) => key === 'work-plans'), false)
})

test('all ERP users see one Departments entry instead of Organizations', () => {
  for (const type of ['ORGANIZATION', 'CLUB']) {
    const prefix = type === 'CLUB' ? 'CLUB' : 'ORG'
    assert.equal(navFor('director', `${prefix}_MEMBER`, false, type).some(item => item[0] === 'organization-departments'), true)
    assert.equal(navFor('worker', `${prefix}_OWNER`, false, type).some(item => item[0] === 'organization-departments'), true)
    for (const role of ['director', 'worker', 'supporter', 'moderator']) {
      const items = navFor(role, `${prefix}_MEMBER`, false, type)
      assert.deepEqual(items.filter(item => item[0] === 'organization-departments').map(item => item[1]), ['Хэлтсүүд'])
      assert.equal(items.some(item => item[0] === 'workspaces' || item[1] === 'Байгууллагууд'), false)
    }
  }
  assert.equal(navFor('admin').some(item => item[1] === 'Байгууллагууд'), true)
})

test('every role starts a fresh login at its dashboard even with an old page in the URL', () => {
  for (const role of ['director', 'worker', 'supporter', 'moderator', 'admin']) {
    const user = { role, apiRole: role.toUpperCase() }
    const expected = role === 'admin' ? 'admin-home' : 'home'
    for (const previous of ['login', 'tasks', 'members', 'organization-departments', 'admin-users', 'admin-login']) {
      assert.equal(entryTabFor(user, previous, true), expected)
    }
    assert.equal(navFor(role)[0][0], expected)
  }
})
test('restoring an existing session preserves a valid page and handles login pages', () => {
  assert.equal(entryTabFor({ role: 'worker' }, 'tasks'), 'tasks')
  assert.equal(entryTabFor({ role: 'moderator' }, 'tasks'), 'tasks')
  assert.equal(entryTabFor({ role: 'admin' }, 'admin-users'), 'admin-users')
  assert.equal(entryTabFor({ role: 'worker' }, 'login'), 'home')
  assert.equal(entryTabFor({ role: 'worker' }, 'admin-users'), 'home')
  assert.equal(entryTabFor({ role: 'admin' }, 'admin-login'), 'admin-home')
})
