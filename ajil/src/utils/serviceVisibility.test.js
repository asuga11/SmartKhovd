import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
import { build } from 'esbuild'

// Render the actual JSX, including stale data, to check that disabled services
// never leave visible cards, links or profile fields in the customer screen.
const built = await build({
  stdin: {
    contents: `
      import React from 'react'
      import { renderToStaticMarkup } from 'react-dom/server'
      import Dashboard from '../pages/shared/DashboardPage.jsx'
      import Profile from '../components/profile/ProfileCard.jsx'
      import Layout from '../components/layout/AppLayout.jsx'
      import AccountTable from '../components/users/UserTable.jsx'
      import Members from '../pages/workspace/MembersPage.jsx'
      export const render = (name, props) => renderToStaticMarkup(React.createElement({ Dashboard, Profile, Layout, AccountTable, Members }[name], props))
    `,
    resolveDir: fileURLToPath(new URL('.', import.meta.url)),
    loader: 'jsx',
  },
  bundle: true, platform: 'node', format: 'cjs', jsx: 'automatic', write: false,
  loader: { '.png': 'dataurl' },
  define: { 'import.meta.env.DEV': 'false', 'import.meta.env.PROD': 'true', 'import.meta.env.VITE_API_URL': '"/api/v1"', 'window.location.origin': '"http://localhost"' },
})
const compiled = { exports: {} }
new Function('require', 'module', 'exports', built.outputFiles[0].text)(createRequire(import.meta.url), compiled, compiled.exports)
const { render } = compiled.exports
const me = { id: 1, role: 'director', fullName: 'Test manager' }

test('member list groups employees by membership department and keeps unassigned members visible', () => {
  const html = render('AccountTable', {
    memberMode: true, workspace: { id: 7, moduleCodes: ['MEMBERS', 'DEPARTMENTS'] },
    departments: [{ id: 11, name: 'Finance' }, { id: 12, name: 'Teaching' }],
    users: [
      { id: 1, fullName: 'Accountant', role: 'worker', departmentId: 11 },
      { id: 2, fullName: 'Teacher', role: 'worker', departmentId: '12' },
      { id: 3, fullName: 'Unassigned member', role: 'worker', departmentId: null },
    ],
  })
  const sections = [...html.matchAll(/<section\b[^>]*aria-label="([^"]+)"[^>]*>(.*?)<\/section>/gs)]
  assert.equal(sections.length, 3)
  const finance = sections.find(section => section[1] === 'Finance гишүүд')[2]
  const teaching = sections.find(section => section[1] === 'Teaching гишүүд')[2]
  const unassigned = sections.find(section => section[1] === 'Хэлтэс оноогоогүй гишүүд')[2]
  assert.match(finance, /Accountant/)
  assert.doesNotMatch(finance, /Teacher|Unassigned member/)
  assert.match(teaching, /Teacher/)
  assert.match(unassigned, /Unassigned member/)
  assert.match(html, /Хэлтсээр шүүх/)

  const disabled = render('AccountTable', { memberMode: true, workspace: { id: 7, moduleCodes: ['MEMBERS'] }, users: [{ id: 1, fullName: 'Employee', role: 'worker' }] })
  assert.doesNotMatch(disabled, /Хэлтсээр шүүх|Хэлтэс оноогоогүй гишүүд/)
})

test('MembersPage derives club and organization leadership access from the selected workspace', () => {
  for (const [type, prefix] of [['CLUB', 'CLUB'], ['ORGANIZATION', 'ORG']]) {
    const props = { workspaceId: 7, workspace: { id: 7, name: 'Selected unit', type, role: `${prefix}_ADMIN`, workRole: 'WORKER', moduleCodes: ['MEMBERS'] }, me: { role: 'worker', apiRole: 'WORKER' } }
    assert.doesNotMatch(render('Members', { ...props, canInvite: false }), /удирдах эрхгүй/)
    assert.match(render('Members', { ...props, workspaceId: 8 }), /удирдах эрхгүй/)
    assert.match(render('Members', { ...props, workspace: { ...props.workspace, role: `${prefix}_MEMBER` }, canInvite: true }), /удирдах эрхгүй/)
  }
})

test('platform admin can edit and delete ERP accounts from All users without a workspace selection', () => {
  const html = render('AccountTable', {
    platformMode: true, canManage: true, allowCreate: false, onSave() {}, onDelete() {},
    users: [{ id: 2, fullName: 'Employee', role: 'worker', apiRole: 'WORKER' }, { id: 3, fullName: 'Administrator', role: 'admin', apiRole: 'ADMIN' }],
  })
  assert.equal(html.includes('Employee-г засах'), true)
  assert.equal(html.includes('Employee-г устгах'), true)
  assert.equal(html.includes('Administrator-г засах'), false)
  assert.equal(html.includes('Administrator-г устгах'), false)
  assert.equal(html.includes('Хэрэглэгч нэмэх'), false)
})

test('dashboard hides all disabled job and request content even when old data is present', () => {
  const props = { me, go() {}, onCreate() {}, tasks: [{ id: 1, title: 'HIDDEN_JOB', status: 'new' }, { id: 3, title: 'HIDDEN_CANCELLED', status: 'cancelled' }], requests: [{ id: 2, title: 'HIDDEN_REQUEST' }] }
  const html = render('Dashboard', { ...props, readOnlyJobs: true, readOnlyRequests: true })
  for (const text of ['HIDDEN_JOB', 'HIDDEN_CANCELLED', 'Цуцлагдсан ажлууд', 'HIDDEN_REQUEST', 'Нийт ажил', 'Ажлын төлөв', 'Долоо хоногийн гүйцэтгэл', 'Сүүлийн ажлууд', 'Шинэ хүсэлтүүд', 'Ажил үүсгэх']) assert.equal(html.includes(text), false, text)
  const requests = render('Dashboard', { ...props, readOnlyJobs: true, readOnlyRequests: false })
  assert.equal(requests.includes('HIDDEN_REQUEST'), true)
  assert.equal(requests.includes('HIDDEN_JOB'), false)
  const jobs = render('Dashboard', { ...props, readOnlyJobs: false, readOnlyRequests: true })
  assert.equal(jobs.includes('HIDDEN_JOB'), true)
  assert.equal(jobs.includes('HIDDEN_REQUEST'), false)
})

test('dashboard counts cancelled work without a separate cancelled list and keeps worker scope', () => {
  const tasks = [
    ...Array.from({ length: 6 }, (_, index) => ({ id: index + 1, title: `Recent ${index}`, status: 'new', created: '2026-11-08', assignee: 2 })),
    { id: 7, title: 'OLDER_CANCELLED_WORK', status: 'cancelled', created: '2026-10-01', updatedAt: '2026-11-08', assignee: 2 },
  ]
  for (const role of ['director', 'supporter']) {
    const html = render('Dashboard', { me: { ...me, role }, tasks, go() {} })
    assert.match(html, /Цуцлагдсан: 1/)
    assert.doesNotMatch(html, /Цуцлагдсан ажлууд/)
    assert.doesNotMatch(html, /OLDER_CANCELLED_WORK/)
  }
  const worker = render('Dashboard', { me: { ...me, role: 'worker' }, tasks, go() {} })
  assert.match(worker, /Цуцлагдсан: 0/)
  assert.doesNotMatch(worker, /OLDER_CANCELLED_WORK/)
  assert.doesNotMatch(worker, /Цуцлагдсан ажлууд/)
})

test('organization and club sidebars and profiles hide unapproved department fields', () => {
  for (const type of ['ORGANIZATION', 'CLUB']) {
    const workspace = { id: 1, type, name: 'Test workspace', moduleCodes: ['REPORTS'] }
    const employment = { status: 'ready', data: { departmentName: 'HIDDEN_DEPARTMENT' } }
    for (const [component, props] of [
      ['Profile', { me, workspace, employment }],
      ['Layout', { me, workspaces: [workspace], activeWorkspaceId: '1', nav: [], employment }],
    ]) {
      const html = render(component, props)
      assert.equal(html.includes('HIDDEN_DEPARTMENT'), false, component)
      assert.equal(html.includes('Харьяа хэлтэс'), false, component)
    }
  }
})
