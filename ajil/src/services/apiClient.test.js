import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule } from 'node:vm'

const source = await readFile(new URL('./apiClient.js', import.meta.url), 'utf8')
const response = (status, data) => ({ status, ok: status < 400, json: async () => data })

test('bulk assignment sends one scoped request with department and direct member IDs', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, options }
    return response(200, { data: [{ id: 1, title: 'Team work', assignedToId: 2 }, { id: 2, title: 'Team work', assignedToId: 3 }] })
  })
  c.api.setActiveWorkspaceId(7)
  const jobs = await c.api.createTasks({ title: ' Team work ', desc: 'Notes', assignedUserIds: ['2', 2], assignedDepartmentIds: ['10'], dueDate: '2026-12-01' })
  assert.ok(sent.url.endsWith('/jobs/bulk'))
  assert.equal(sent.options.headers['X-Workspace-ID'], '7')
  const body = JSON.parse(sent.options.body)
  assert.deepEqual(body.assignedUserIds, [2])
  assert.deepEqual(body.assignedDepartmentIds, [10])
  assert.equal(body.job.title, 'Team work')
  assert.equal(body.job.description, 'Notes')
  assert.equal(body.job.dueDate, '2026-12-01')
  assert.equal(jobs.length, 2)
  assert.equal(jobs[1].assignedTo, 3)
})

test('password change rotates tokens without sending a workspace or changing password whitespace', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, options }
    return response(200, { data: { accessToken: 'changed-access', refreshToken: 'changed-refresh' } })
  })
  c.api.setActiveWorkspaceId(7)
  assert.equal(await c.api.changePassword(' old password ', 'newpass8'), true)
  assert.ok(sent.url.endsWith('/auth/change-password'))
  assert.equal(sent.options.headers['X-Workspace-ID'], undefined)
  assert.equal(sent.options.headers.Authorization, 'Bearer old-access')
  assert.deepEqual(JSON.parse(sent.options.body), { currentPassword: ' old password ', newPassword: 'newpass8' })
  assert.equal(c.storage.get('token'), 'changed-access')
  assert.equal(c.storage.get('refreshToken'), 'changed-refresh')
  assert.equal(c.storage.get('activeWorkspaceId'), '7')
})

test('an incorrect current password leaves the existing session intact', async () => {
  const c = await client(async () => response(400, { message: 'Одоогийн нууц үг буруу байна.' }))
  await assert.rejects(c.api.changePassword('wrong', 'newpass8'), /Одоогийн нууц үг буруу/)
  assert.equal(c.storage.get('token'), 'old-access')
  assert.equal(c.storage.get('refreshToken'), 'old-refresh')
})

test('meeting recorder conflicts preserve the HTTP status and use the revision shown to the manager', async () => {
  const c = await client(async (url, options) => {
    assert.ok(url.endsWith('/workspaces/7/meetings/12/minutes/recorder'))
    assert.deepEqual(JSON.parse(options.body), { userId: 2, revision: 4 })
    return response(409, { message: 'Томилгоо шинэчлэгдсэн байна.' })
  })
  await assert.rejects(c.api.assignMeetingRecorder(7, 12, 2, 4), { status: 409, message: 'Томилгоо шинэчлэгдсэн байна.' })
})

test('public job creation and comments use the active workspace and preserve the public flag', async () => {
  const sent = []
  const c = await client(async (url, options) => {
    sent.push({ url, options })
    return response(200, { data: url.endsWith('/comments') ? true : { id: 7, assignedToId: 2, isPublic: true } })
  })
  c.api.setActiveWorkspaceId(4)
  const task = await c.api.createTask({ title: 'Shared work', assignedTo: '2', isPublic: true })
  assert.equal(task.isPublic, true)
  assert.equal(task.assignedTo, 2)
  assert.equal(JSON.parse(sent[0].options.body).isPublic, true)
  assert.equal(JSON.parse(sent[0].options.body).assignedTo, 2)
  await c.api.commentJob(7, '  Ready to help  ')
  assert.ok(sent[1].url.endsWith('/jobs/7/comments'))
  assert.equal(sent[1].options.headers['X-Workspace-ID'], '4')
  assert.deepEqual(JSON.parse(sent[1].options.body), { comment: 'Ready to help' })
})

test('job cancellation sends the reason to the scoped cancel endpoint and retains cancelled status', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, options }
    return response(200, { data: { id: 7, status: 'CANCELLED', assignedToId: 4 } })
  })
  c.api.setActiveWorkspaceId(2)
  const job = await c.api.cancelJob(7, 'Ажил давхардсан')
  assert.ok(sent.url.endsWith('/jobs/7/cancel'))
  assert.equal(sent.options.method, 'PATCH')
  assert.equal(sent.options.headers['X-Workspace-ID'], '2')
  assert.deepEqual(JSON.parse(sent.options.body), { reason: 'Ажил давхардсан' })
  assert.equal(job.status, 'cancelled')
})

test('report preview and export use identical date and status filters in the active workspace', async () => {
  const sent = []
  const c = await client(async (url, options) => {
    sent.push({ url: new URL(url), options })
    return { ...response(200, { data: { total: 2 } }), blob: async () => 'csv' }
  })
  c.api.setActiveWorkspaceId(7)
  await c.api.previewReport('jobs', '2026-11-01', '2026-11-08', 'DONE')
  await c.api.exportReport('jobs', '2026-11-01', '2026-11-08', 'DONE')
  assert.equal(sent[0].url.pathname.endsWith('/reports/preview'), true)
  assert.equal(sent[1].url.pathname.endsWith('/reports/export'), true)
  for (const request of sent) {
    assert.equal(request.url.searchParams.get('status'), 'DONE')
    assert.equal(request.url.searchParams.get('from'), '2026-11-01')
    assert.equal(request.url.searchParams.get('to'), '2026-11-08')
    assert.equal(request.options.headers['X-Workspace-ID'], '7')
  }
})

test('a delayed sign-in cannot restore credentials after logout', async () => {
  let finish
  const c = await client(url => url.endsWith('/auth/logout') ? response(200, {}) : new Promise(resolve => { finish = resolve }))
  const pending = c.api.loginErp('worker', 'password')
  c.api.logout()
  finish(response(200, { data: { accessToken: 'stale', refreshToken: 'stale-refresh', user: { id: 1 } } }))
  await assert.rejects(pending)
  assert.equal(c.storage.has('token'), false)
  assert.equal(c.storage.has('currentUserProfile'), false)
})

test('logout during JSON parsing prevents an old profile from being cached', async () => {
  let finish
  const c = await client(async url => url.endsWith('/auth/logout') ? response(200, {}) : {
    status: 200, ok: true, json: () => new Promise(resolve => { finish = resolve }),
  })
  const pending = c.api.me()
  await new Promise(resolve => setImmediate(resolve))
  c.api.logout()
  finish({ data: { id: 1, fullName: 'Old user' } })
  await assert.rejects(pending)
  assert.equal(c.storage.has('currentUserProfile'), false)
})

test('a new session can refresh while the previous session refresh is still pending', async () => {
  let finishOldRefresh
  let refreshes = 0
  const c = await client(async (url, options) => {
    if (url.endsWith('/auth/logout')) return response(200, {})
    if (url.endsWith('/auth/erp/login')) return response(200, { data: { accessToken: 'login-access', refreshToken: 'login-refresh', user: { id: 2 } } })
    if (url.endsWith('/auth/refresh')) {
      refreshes++
      if (refreshes === 1) return new Promise(resolve => { finishOldRefresh = resolve })
      return response(200, { data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })
    }
    return options.headers.Authorization === 'Bearer new-access' ? response(200, { data: [] }) : response(401, {})
  })
  const old = c.api.tasks()
  const oldRejected = assert.rejects(old)
  await new Promise(resolve => setImmediate(resolve))
  c.api.logout()
  await c.api.loginErp('new-user', 'password')
  const current = c.api.tasks()
  await new Promise(resolve => setImmediate(resolve))
  finishOldRefresh(response(200, { data: { accessToken: 'stale', refreshToken: 'stale-refresh' } }))
  await oldRejected
  await current
  assert.equal(refreshes, 2)
  assert.equal(c.storage.get('token'), 'new-access')
})

for (const kind of ['job', 'request']) {
  test(`${kind} upload follow-up requests retain the original workspace`, async () => {
    const sent = []
    let finish
    const c = await client(async (url, options) => {
      sent.push({ url, options })
      if (options.method === 'POST') return new Promise(resolve => { finish = resolve })
      return response(200, { data: url.endsWith('/files') ? [] : { id: 10 } })
    }, { browser: { FormData, Blob } })
    c.api.setActiveWorkspaceId(1)
    const pending = kind === 'job' ? c.api.upload(10, new Blob(['file'])) : c.api.uploadRequestFile(10, new Blob(['file']))
    c.api.setActiveWorkspaceId(2)
    finish(response(200, { data: {} }))
    await pending
    assert.equal(sent.length, 3)
    for (const request of sent) assert.equal(request.options.headers['X-Workspace-ID'], '1')
  })

  test(`${kind} upload reports attachment reload failures instead of returning an empty list`, async () => {
    const c = await client(async (url, options) => {
      if (options.method === 'POST') return response(200, { data: {} })
      if (url.endsWith('/files')) return response(503, { message: 'Attachment lookup unavailable' })
      return response(200, { data: { id: 10 } })
    }, { browser: { FormData, Blob } })
    const pending = kind === 'job' ? c.api.upload(10, new Blob(['file'])) : c.api.uploadRequestFile(10, new Blob(['file']))
    await assert.rejects(pending, /Attachment lookup unavailable/)
  })
}

test('logout while a report body is downloading prevents a stale download', async () => {
  let finish
  const c = await client(async url => url.endsWith('/auth/logout') ? response(200, {}) : {
    status: 200, ok: true, blob: () => new Promise(resolve => { finish = resolve }),
  })
  const pending = c.api.exportReport('jobs', '2026-11-01', '2026-11-08')
  await new Promise(resolve => setImmediate(resolve))
  c.api.logout()
  finish(new Blob(['old report']))
  await assert.rejects(pending)
})

async function client(fetch, { hostname = 'localhost', apiUrl, production = false, browser = {} } = {}) {
  const storage = new Map([['token', 'old-access'], ['refreshToken', 'old-refresh']])
  const sessionStorage = {
    getItem: key => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: key => storage.delete(key),
  }
  let reloads = 0
  const location = { protocol: 'http:', hostname, origin: `http://${hostname}:5174`, reload: () => { reloads++ } }
  const context = createContext({ window: { location }, location, sessionStorage, localStorage: sessionStorage, URL, URLSearchParams, fetch, ...browser })
  const module = new SourceTextModule(source, { context, initializeImportMeta: meta => { meta.env = { PROD: production, ...(apiUrl ? { VITE_API_URL: apiUrl } : {}) } } })
  await module.link(() => { throw new Error('Unexpected import') })
  await module.evaluate()
  return { api: module.namespace.api, storage, reloads: () => reloads }
}

test('platform account editing and deletion do not depend on a selected workspace', async () => {
  const sent = []
  const c = await client(async (url, options) => {
    sent.push({ url, options })
    return response(200, { data: { id: 42, role: 'WORKER' } })
  })
  c.storage.set('activeWorkspaceId', '999')
  await c.api.updatePlatformUser(42, { fullName: 'Updated name' })
  await c.api.deletePlatformUser(42)
  assert.equal(sent[0].options.method, 'PUT')
  assert.equal(sent[1].options.method, 'DELETE')
  for (const request of sent) {
    assert.equal(request.url.endsWith('/platform/users/42'), true)
    assert.equal(request.options.headers['X-Workspace-ID'], undefined)
  }
})

test('platform service catalog and saved selections ignore the active ERP workspace', async () => {
  const sent = []
  const c = await client(async (url, options) => {
    sent.push({ url, options })
    return response(200, { data: [{ code: 'JOBS', status: 'ENABLED' }] })
  })
  c.storage.set('activeWorkspaceId', '999')
  const catalog = await c.api.platformModules()
  const selected = await c.api.platformWorkspaceModules(42)
  assert.equal(catalog[0].code, 'JOBS')
  assert.equal(selected[0].status, 'ENABLED')
  assert.equal(sent[0].url.endsWith('/platform/modules'), true)
  assert.equal(sent[1].url.endsWith('/platform/workspaces/42/modules'), true)
  for (const request of sent) assert.equal(request.options.headers['X-Workspace-ID'], undefined)
})

test('workspace creation includes service choices in multipart metadata', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, options }
    return response(200, { data: { id: 42 } })
  }, { browser: { FormData, Blob } })
  const logo = new Blob(['image'], { type: 'image/png' })
  await c.api.createPlatformWorkspace({ name: 'Club', type: 'CLUB', moduleCodes: ['JOBS', 'MEMBERS'] }, logo)
  const metadata = JSON.parse(await sent.options.body.get('workspace').text())
  assert.deepEqual(metadata.moduleCodes, ['JOBS', 'MEMBERS'])
  assert.equal(sent.options.headers['X-Workspace-ID'], undefined)
})

test('platform workspace deletion ignores any selected ERP workspace', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, options }
    return response(200, { success: true, data: null })
  })
  c.storage.set('activeWorkspaceId', '999')
  await c.api.deletePlatformWorkspace(42)
  assert.equal(sent.url.endsWith('/platform/workspaces/42'), true)
  assert.equal(sent.options.method, 'DELETE')
  assert.equal(sent.options.headers['X-Workspace-ID'], undefined)
})

test('concurrent unauthorized requests share one refresh operation', async () => {
  let refreshes = 0
  const c = await client(async (url, options) => {
    if (url.endsWith('/auth/refresh')) {
      refreshes++
      await new Promise(resolve => setTimeout(resolve, 10))
      return response(200, { data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })
    }
    if (options.headers.Authorization === 'Bearer old-access') return response(401, {})
    return response(200, { data: [] })
  })
  await Promise.all([c.api.tasks(), c.api.requests(), c.api.departments()])
  assert.equal(refreshes, 1)
  assert.equal(c.storage.get('refreshToken'), 'new-refresh')
  assert.equal(c.reloads(), 0)
})

test('a delayed 401 retries with the token already refreshed by another request', async () => {
  let refreshes = 0
  let releaseDelayed
  const delayed = new Promise(resolve => { releaseDelayed = resolve })
  const c = await client(async (url, options) => {
    if (url.endsWith('/auth/refresh')) {
      refreshes++
      return response(200, { data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })
    }
    if (options.headers.Authorization === 'Bearer old-access') {
      if (url.endsWith('/requests')) await delayed
      return response(401, {})
    }
    return response(200, { data: [] })
  })
  const pending = c.api.requests()
  await c.api.tasks()
  releaseDelayed()
  await pending
  assert.equal(refreshes, 1)
  assert.equal(c.reloads(), 0)
})

test('failed refresh clears the expired session', async () => {
  const c = await client(async () => response(401, { message: 'Invalid token' }))
  await assert.rejects(c.api.tasks())
  assert.equal(c.storage.has('token'), false)
  assert.equal(c.storage.has('refreshToken'), false)
  assert.equal(c.reloads(), 1)
})

test('a retried request keeps its original workspace after switching', async () => {
  const requestedWorkspaces = []
  const c = await client(async (url, options) => {
    if (url.endsWith('/auth/refresh')) {
      c.storage.set('activeWorkspaceId', '2')
      return response(200, { data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })
    }
    requestedWorkspaces.push(options.headers['X-Workspace-ID'])
    return options.headers.Authorization === 'Bearer old-access' ? response(401, {}) : response(200, { data: [] })
  })
  c.storage.set('activeWorkspaceId', '1')
  await c.api.tasks()
  assert.deepEqual(requestedWorkspaces, ['1', '1'])
})

test('refresh finishing after logout cannot restore the session', async () => {
  let releaseRefresh
  let refreshStarted
  const started = new Promise(resolve => { refreshStarted = resolve })
  const waiting = new Promise(resolve => { releaseRefresh = resolve })
  const c = await client(async url => {
    if (url.endsWith('/auth/refresh')) {
      refreshStarted()
      await waiting
      return response(200, { data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })
    }
    return response(401, {})
  })
  const pending = c.api.tasks()
  await started
  c.storage.clear()
  releaseRefresh()
  await assert.rejects(pending)
  assert.equal(c.storage.has('token'), false)
})

test('creating a job sends the selected assignee in the same request', async () => {
  const calls = []
  const c = await client(async (url, options) => {
    calls.push({ url, options })
    return response(200, { data: { id: 10, title: 'Task', assignedToId: 7, status: 'NEW' } })
  })
  const job = await c.api.createTask({ title: 'Task', assignedTo: '7' })
  assert.equal(calls.length, 1)
  assert.equal(JSON.parse(calls[0].options.body).assignedTo, 7)
  assert.equal(job.assignedTo, 7)
})

test('workspace members are usable as assignee options and assignment returns the updated job', async () => {
  const c = await client(async url => response(200, { data: url.endsWith('/assignees')
    ? [{ userId: 7, fullName: 'Member', role: 'ORG_MEMBER' }]
    : { id: 10, assignedToId: 7, assignedToName: 'Member', status: 'NEW' } }))
  const members = await c.api.jobAssignees()
  assert.equal(members[0].id, 7)
  assert.equal(members[0].membershipRole, 'ORG_MEMBER')
  const job = await c.api.assignJob(10, 7)
  assert.equal(job.assignedTo, 7)
  assert.equal(job.assignedToName, 'Member')
})

test('localhost and LAN frontends use their matching backend while keeping localhost configuration', async () => {
  for (const hostname of ['localhost', '10.1.3.120']) {
    for (const apiUrl of [undefined, 'http://localhost:8080/api/v1']) {
      let requestedUrl
      const c = await client(async url => {
        requestedUrl = url
        return response(200, { data: [] })
      }, { hostname, apiUrl })
      await c.api.tasks()
      assert.equal(requestedUrl, `http://${hostname}:8080/api/v1/jobs`)
    }
  }
})

test('a request from an old session cannot retry as a newly logged in user', async () => {
  let finishOldRequest
  const waiting = new Promise(resolve => { finishOldRequest = resolve })
  let jobRequests = 0
  const c = await client(async url => {
    if (url.endsWith('/auth/login')) return response(200, { data: { accessToken: 'new-user-access', refreshToken: 'new-user-refresh', user: { id: 2, role: 'WORKER' } } })
    jobRequests++
    await waiting
    return response(401, {})
  })
  const pending = c.api.tasks()
  await c.api.login('new-user', 'password')
  finishOldRequest()
  await assert.rejects(pending)
  assert.equal(jobRequests, 1)
  assert.equal(c.storage.get('token'), 'new-user-access')
  assert.equal(c.reloads(), 0)
})

test('cancelled jobs retain their status', async () => {
  const c = await client(async () => response(200, { data: [{ id: 1, status: 'CANCELLED' }] }))
  assert.equal((await c.api.tasks())[0].status, 'cancelled')
})

test('organization overview preserves the unassigned selection and normalizes work items', async () => {
  const urls = []
  const c = await client(async url => {
    urls.push(url)
    return response(200, { data: { departments: [], members: [],
      jobs: [{ id: 1, jobCode: 'JOB-1', status: 'IN_PROGRESS', orgDepartmentId: 7 }],
      requests: [{ id: 2, title: 'Request', description: 'Details', requestedByName: 'Employee', status: 'NEW' }],
    } })
  })
  const result = await c.api.organizationOverview(4, '0')
  assert.equal(urls[0], 'http://localhost:8080/api/v1/workspaces/4/overview?departmentId=0')
  assert.equal(result.jobs[0].status, 'progress')
  assert.equal(result.jobs[0].orgDepartmentId, 7)
  assert.equal(result.requests[0].requesterName, 'Employee')
  assert.equal(result.requests[0].desc, 'Details')
  await c.api.organizationOverview(4, '')
  assert.equal(urls[1], 'http://localhost:8080/api/v1/workspaces/4/overview')
})

test('admin and ERP sign-in use separate endpoints and failed area sign-in keeps no credentials', async () => {
  const urls = []
  const c = await client(async url => {
    urls.push(url)
    if (url.endsWith('/auth/admin/login')) return response(200, { data: { accessToken: 'admin-access', user: { id: 1, role: 'ADMIN' } } })
    return response(403, { message: 'Wrong login area' })
  })
  assert.equal((await c.api.loginAdmin('admin', 'password')).role, 'admin')
  assert.equal(c.storage.get('token'), 'admin-access')
  await assert.rejects(c.api.loginErp('admin', 'password'), /Wrong login area/)
  assert.equal(c.storage.has('token'), false)
  assert.equal(urls[0].endsWith('/auth/admin/login'), true)
  assert.equal(urls[1].endsWith('/auth/erp/login'), true)
})

test('platform summary ignores ERP selection and account management uses its explicit organization', async () => {
  const calls = []
  const c = await client(async (url, options) => {
    calls.push({ url, headers: options.headers })
    return response(200, { data: [] })
  })
  c.storage.set('activeWorkspaceId', '1')
  await c.api.platformOverview()
  await c.api.platformUsers('2')
  await c.api.platformUsers()
  assert.equal(calls[0].headers['X-Workspace-ID'], undefined)
  assert.equal(calls[1].headers['X-Workspace-ID'], '2')
  assert.equal(calls[1].url.endsWith('/platform/users'), true)
  assert.equal(calls[2].headers['X-Workspace-ID'], undefined)
  assert.equal(calls[2].url.endsWith('/platform/users'), true)
})

test('admin creates an ERP user in the selected workspace without replacing its session', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, ...options }
    return response(200, { data: { id: 25, username: 'new-worker', role: 'WORKER' } })
  })
  c.storage.set('activeWorkspaceId', '99')
  const payload = { username: 'new-worker', fullName: 'New Worker', email: 'worker@example.com', password: 'strong-password', role: 'WORKER', workspaceIds: [2] }
  const user = await c.api.createPlatformUser('2', payload)
  assert.equal(sent.url.endsWith('/platform/users'), true)
  assert.equal(sent.method, 'POST')
  assert.equal(sent.headers['X-Workspace-ID'], '2')
  assert.equal(sent.headers.Authorization, 'Bearer old-access')
  assert.deepEqual(JSON.parse(sent.body), payload)
  assert.equal(user.role, 'worker')
  assert.equal(c.storage.get('token'), 'old-access')
  assert.equal(c.storage.get('refreshToken'), 'old-refresh')
})

test('workspace errors are reported without repeating the operation through legacy endpoints', async () => {
  const calls = []
  const c = await client(async url => {
    calls.push(url)
    return response(403, { message: 'Access denied' })
  })
  await assert.rejects(c.api.workspaces(), /Access denied/)
  await assert.rejects(c.api.switchWorkspace(2), /Access denied/)
  assert.equal(calls.length, 2)
  assert.equal(calls[0].endsWith('/auth/workspaces'), true)
  assert.equal(calls[1].endsWith('/auth/switch-workspace'), true)
})

test('production defaults to the same-origin proxy, including the frontend port', async () => {
  for (const hostname of ['167.86.123.165', 'other.example']) {
    let requestedUrl
    const c = await client(async url => { requestedUrl = url; return response(200, { data: [] }) }, { hostname, production: true })
    await c.api.tasks()
    assert.equal(requestedUrl, `http://${hostname}:5174/api/v1/jobs`)
  }
})

test('production preserves an explicitly configured API without rewriting its hostname', async () => {
  for (const apiUrl of ['https://api.example/api/v1', 'http://localhost:8080/api/v1']) {
    let requestedUrl
    const c = await client(async url => { requestedUrl = url; return response(200, { data: [] }) },
      { hostname: '167.86.123.165', apiUrl, production: true })
    await c.api.tasks()
    assert.equal(requestedUrl, `${apiUrl}/jobs`)
  }
})

test('same-origin production requests preserve HTTPS', async () => {
  let requestedUrl
  const location = { protocol: 'https:', hostname: '167.86.123.165', origin: 'https://167.86.123.165' }
  const c = await client(async url => { requestedUrl = url; return response(200, { data: [] }) },
    { production: true, browser: { window: { location } } })
  await c.api.tasks()
  assert.equal(requestedUrl, 'https://167.86.123.165/api/v1/jobs')
})

test('attachment downloads preserve the original Excel filename and extension', async () => {
  let downloadedName, revoked
  const link = { click() { downloadedName = this.download }, remove() {} }
  class DownloadURL extends URL {
    static createObjectURL() { return 'blob:excel-download' }
    static revokeObjectURL(url) { revoked = url }
  }
  const c = await client(async () => ({ status: 200, ok: true, blob: async () => ({}) }), {
    browser: { URL: DownloadURL, document: { createElement: () => link, body: { appendChild() {} } }, setTimeout: callback => callback() },
  })
  await c.api.downloadFile(7, 'C:\\uploads\\Монгол тайлан.xlsx')
  assert.equal(downloadedName, 'Монгол тайлан.xlsx')
  assert.equal(revoked, 'blob:excel-download')
})

test('notification endpoints preserve the selected workspace and explicit read/preference operations', async () => {
  const sent = []
  const c = await client(async (url, options) => { sent.push({ url, options }); return response(200, { data: { items: [], unreadCount: 0 } }) })
  c.storage.set('activeWorkspaceId', '42')
  await c.api.notifications({ before: 123, unreadOnly: true, limit: 10 })
  await c.api.readNotification(123)
  await c.api.readAllNotifications()
  await c.api.notificationPreferences()
  await c.api.saveNotificationPreferences(false)
  assert.equal(new URL(sent[0].url).searchParams.get('before'), '123')
  assert.equal(new URL(sent[0].url).searchParams.get('unreadOnly'), 'true')
  assert.equal(sent[1].options.method, 'PATCH')
  assert.equal(sent[2].url.endsWith('/notifications/read-all'), true)
  assert.equal(JSON.parse(sent[4].options.body).remindersEnabled, false)
  for (const request of sent) assert.equal(request.options.headers['X-Workspace-ID'], '42')
})

test('report export downloads use scoped dates and retain server validation errors', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, options }
    return { status: 200, ok: true, blob: async () => 'csv-content' }
  })
  c.storage.set('activeWorkspaceId', '7')
  assert.equal(await c.api.exportReport('jobs', '2026-11-01', '2026-11-07'), 'csv-content')
  assert.equal(sent.options.headers['X-Workspace-ID'], '7')
  assert.equal(new URL(sent.url).searchParams.get('from'), '2026-11-01')
  const failed = await client(async () => response(400, { message: 'Огнооны хүрээг багасгана уу.' }))
  await assert.rejects(failed.api.exportReport('jobs', '2025-01-01', '2026-11-07'), /Огнооны хүрээг багасгана уу/)
})

test('approval sends assignment in the acceptance transaction and normalizes the returned linked job', async () => {
  let sent
  const c = await client(async (url, options) => {
    sent = { url, options }
    return response(200, { data: { id: 7, status: 'ACCEPTED', linkedJob: { id: 9, jobCode: 'JOB-9', assignedToId: 3, status: 'NEW' } } })
  })
  c.storage.set('activeWorkspaceId', '42')
  const accepted = await c.api.acceptRequest(7, { assignedTo: 3, dueDate: '2026-11-10' })
  assert.equal(sent.url.endsWith('/requests/7/accept'), true)
  assert.equal(sent.options.method, 'PATCH')
  assert.equal(sent.options.headers['X-Workspace-ID'], '42')
  assert.equal(JSON.parse(sent.options.body).assignedTo, 3)
  assert.equal(accepted.linkedJob.assignedTo, 3)
  assert.equal(accepted.linkedJob.code, 'JOB-9')
  assert.equal(accepted.linkedJob.status, 'new')
})
