import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'

const source = await readFile(new URL('./useAppData.js', import.meta.url), 'utf8')

async function hook({ activeId = null, list = async () => [], accept = async () => ({}), cancel = async () => ({}), create = async () => ({}), createBulk = async () => [], upload = async () => ({}), requestAccept = async () => ({}), files = async () => [], logs = async () => [] } = {}) {
  let workspaceId = activeId
  const calls = []
  const updates = []
  const context = createContext({ setTimeout: () => 0, clearTimeout: () => {} })
  const jobService = {
    list: async (...args) => { calls.push(args); return list(...args) },
    get: async () => { calls.push('get'); return { id: 1 } },
    assignees: async () => { calls.push('assignees'); return [] },
    accept,
    cancel,
    create,
    createBulk,
    logs,
  }
  const exports = {
    react: {
      useRef: initial => ({ current: initial }),
      useEffect: () => {},
      useState: initial => [initial, value => updates.push(value)],
    },
    '../services/jobService.js': { jobService },
    '../services/workspaceService.js': { workspaceService: { activeId: () => workspaceId, reportData: async () => { calls.push('reports'); return { jobs: [], requests: [] } } } },
  }
  for (const name of ['request', 'department', 'file']) {
    exports[`../services/${name}Service.js`] = { [`${name}Service`]: {
      list: async () => { calls.push(name); return [] },
    } }
  }
  exports['../services/fileService.js'].fileService.uploadToJob = upload
  exports['../services/fileService.js'].fileService.listForJob = files
  exports['../services/requestService.js'].requestService.accept = async (...args) => { calls.push({ approval: args }); return requestAccept(...args) }
  const module = new SourceTextModule(source, { context })
  await module.link(specifier => {
    const values = exports[specifier]
    return new SyntheticModule(Object.keys(values), function () {
      for (const [name, value] of Object.entries(values)) this.setExport(name, value)
    }, { context })
  })
  await module.evaluate()
  return { data: module.namespace.default(), calls, updates, switchTo: id => { workspaceId = id } }
}

test('bulk creation attaches context files to every member job and publishes all created jobs', async () => {
  const uploads = []
  const h = await hook({ activeId: '1', createBulk: async () => [{ id: 1, assignedTo: 11 }, { id: 2, assignedTo: 12 }], upload: async (id, file) => { uploads.push([id, file]); return { id, files: [file] } } })
  const saved = await h.data.create({ assignmentMode: 'multiple', title: 'Team work', assignedUserIds: [11, 12], files: ['context'] })
  assert.deepEqual(uploads, [[1, 'context'], [2, 'context']])
  assert.equal(saved.length, 2)
  const updater = h.updates.find(update => typeof update === 'function')
  assert.deepEqual(Array.from(updater([]), job => job.id), [1, 2])
})

test('a bulk creation completing after workspace switch cannot publish jobs or start attachments', async () => {
  let finish
  const uploads = []
  const h = await hook({ activeId: '1', createBulk: () => new Promise(resolve => { finish = resolve }), upload: async (...args) => { uploads.push(args); return {} } })
  const pending = h.data.create({ assignmentMode: 'multiple', files: ['file'] })
  h.switchTo('2'); h.updates.length = 0
  finish([{ id: 1 }])
  assert.equal(await pending, null)
  assert.equal(uploads.length, 0)
  assert.equal(h.updates.length, 0)
})

test('a cancellation completing after a workspace switch cannot update the next workspace', async () => {
  let finish
  const h = await hook({ activeId: '1', cancel: () => new Promise(resolve => { finish = resolve }) })
  const pending = h.data.cancel({ id: 7, status: 'new' }, 'Duplicate work')
  h.switchTo('2')
  finish({ id: 7, status: 'cancelled' })
  assert.equal(await pending, null)
  assert.equal(h.updates.length, 0)
})

test('an older background refresh cannot undo a completed cancellation', async () => {
  let finish
  const h = await hook({ activeId: '1', list: () => new Promise(resolve => { finish = resolve }), cancel: async () => ({ id: 7, status: 'cancelled' }) })
  const pending = h.data.refreshJobs()
  await h.data.cancel({ id: 7, status: 'new' }, 'Duplicate work')
  const applied = h.updates.length
  finish([{ id: 7, status: 'new' }])
  assert.equal(await pending, null)
  assert.equal(h.updates.length, applied)
})

test('overlapping refreshes keep the latest requested list', async () => {
  const finish = []
  const h = await hook({ activeId: '1', list: () => new Promise(resolve => finish.push(resolve)) })
  const old = h.data.refreshJobs(), current = h.data.refreshJobs()
  finish[1]([{ id: 7, status: 'cancelled' }])
  await current
  const applied = h.updates.length
  finish[0]([{ id: 7, status: 'new' }])
  assert.equal(await old, null)
  assert.equal(h.updates.length, applied)
})

test('reports-only workspaces use the read-only report API without enabling job or request operations', async () => {
  const h = await hook({ activeId: '1' })
  await h.data.load('director', 1, ['REPORTS'])
  assert.deepEqual(h.calls, ['reports'])
  await h.data.refreshJobs()
  await h.data.loadJob(1)
  assert.deepEqual(h.calls, ['reports'])
})

test('requests-only workspaces never load jobs or assignment data', async () => {
  const h = await hook({ activeId: '1' })
  await h.data.load('director', 1, ['REQUESTS'])
  assert.deepEqual(h.calls, ['request'])
})

test('disabled services produce no background API requests', async () => {
  const h = await hook({ activeId: '1' })
  await h.data.load('director', 1, [])
  assert.equal(h.calls.length, 0)
  await h.data.refreshJobs()
  await h.data.loadJob(1)
  await h.data.loadAssignees()
  assert.equal(h.calls.length, 0)
})

test('jobs-only workspaces never fetch requests', async () => {
  const h = await hook({ activeId: '1' })
  await h.data.load('director', 1, ['JOBS'])
  assert.equal(h.calls.includes('request'), false)
  assert.equal(h.calls.includes('department'), true)
})

test('no workspace means no jobs, details, assignees or initial-load requests', async () => {
  const h = await hook()
  assert.equal((await h.data.refreshJobs()).length, 0)
  assert.equal(await h.data.loadJob(1), null)
  assert.equal(await h.data.loadAssignees(), null)
  assert.equal((await h.data.load('director', 1)).length, 0)
  assert.equal(h.calls.length, 0)
  assert.equal(h.updates.length, 0)
})

test('the platform administrator never loads customer ERP data through the ERP hook', async () => {
  const h = await hook({ activeId: '1' })
  assert.equal((await h.data.load('admin', 1)).length, 0)
  assert.equal(h.calls.length, 0)
})

test('refresh begins after choosing a workspace', async () => {
  const h = await hook({ list: async () => [{ id: 1, title: 'Task' }] })
  await h.data.refreshJobs()
  h.switchTo('1')
  const jobs = await h.data.refreshJobs()
  assert.equal(h.calls.length, 1)
  assert.equal(jobs[0].id, 1)
  assert.equal(h.updates.length, 1)
})

test('a response arriving after a workspace change cannot overwrite current jobs', async () => {
  let resolveJobs
  const waiting = new Promise(resolve => { resolveJobs = resolve })
  const h = await hook({ activeId: '1', list: () => waiting })
  const pending = h.data.refreshJobs()
  h.switchTo('2')
  resolveJobs([{ id: 1 }])
  assert.equal((await pending).length, 0)
  assert.equal(h.updates.length, 0)
})

test('a completed mutation from a previous workspace cannot update jobs or show a toast', async () => {
  let finish
  const h = await hook({ activeId: '1', accept: () => new Promise(resolve => { finish = resolve }) })
  const pending = h.data.accept({ id: 1 })
  h.switchTo('2')
  finish({ id: 1, status: 'progress' })
  assert.equal(await pending, null)
  assert.equal(h.updates.length, 0)
})

test('a failed mutation after logout cannot display an error in the next session', async () => {
  let fail
  const h = await hook({ activeId: '1', accept: () => new Promise((resolve, reject) => { fail = reject }) })
  const pending = h.data.accept({ id: 1 })
  h.data.reset()
  h.updates.length = 0
  fail(new Error('Old session error'))
  assert.equal(await pending, null)
  assert.equal(h.updates.length, 0)
})

test('workspace switching during upload does not append the old job to the new list', async () => {
  let finishUpload
  let started
  const uploading = new Promise(resolve => { started = resolve })
  const h = await hook({ activeId: '1', create: async () => ({ id: 1 }), upload: () => {
    started()
    return new Promise(resolve => { finishUpload = resolve })
  } })
  const pending = h.data.create({ title: 'Old workspace job', files: ['file'] })
  await uploading
  h.switchTo('2')
  h.updates.length = 0
  finishUpload({ id: 1 })
  assert.equal(await pending, null)
  assert.equal(h.updates.length, 0)
})

test('initial API failures are reported while successful sections still load', async () => {
  const h = await hook({ activeId: '1', list: async () => { throw new Error('Offline') } })
  assert.equal((await h.data.load('director', 1)).length, 0)
  assert.ok(h.updates.some(value => typeof value === 'string' && value.includes('Ажлууд:')))
  assert.ok(h.updates.includes(false))
})
test('an initial load from a previous workspace cannot publish data or errors', async () => {
  let finish
  const h = await hook({ activeId: '1', list: () => new Promise(resolve => { finish=resolve }) })
  const pending = h.data.load('director', 1)
  h.switchTo('2'); h.updates.length=0
  finish([{id:1}]); await pending
  assert.equal(h.updates.length,0)
})

test('approval creates and assigns the linked job through one atomic request', async () => {
  const h = await hook({ activeId: '1', create: async () => { throw new Error('Separate job creation must not run') },
    requestAccept: async () => ({ id: 7, approved: true, linkedJob: { id: 9, requestId: 7, assignedTo: 3 } }) })
  assert.equal(await h.data.actions.approve({ id: 7, dueDate: '2026-11-10', jobDescription: 'Approval details' }, '3'), true)
  assert.equal(h.calls.length, 1)
  assert.equal(h.calls[0].approval[0], 7)
  assert.equal(h.calls[0].approval[1].assignedTo, 3)
  assert.equal(h.calls[0].approval[1].dueDate, '2026-11-10')
  assert.equal(h.calls[0].approval[1].jobDescription, 'Approval details')
  const update = h.updates.filter(value => typeof value === 'function').at(-1)
  assert.equal(update([{ id: 9, title: 'Old' }]).length, 1)
  assert.equal(update([])[0].id, 9)
})

test('an approval completing after a workspace switch publishes no linked job', async () => {
  let finish
  const h = await hook({ activeId: '1', requestAccept: () => new Promise(resolve => { finish = resolve }) })
  const pending = h.data.actions.approve({ id: 7 }, 3)
  h.switchTo('2')
  finish({ id: 7, linkedJob: { id: 9 } })
  assert.equal(await pending, false)
  assert.equal(h.updates.length, 0)
})

test('partial detail failures preserve successful data and expose an explicit retryable error', async () => {
  let offline = true
  const h = await hook({ activeId: '1', files: async () => [{ id: 4 }], logs: async () => { if (offline) throw new Error('Offline'); return [{ id: 5 }] } })
  const failed = await h.data.loadJobExtras(1)
  assert.equal(failed.files[0].id, 4)
  assert.equal(failed.logsError, true)
  assert.match(failed.error, /Үйлдлийн түүх/)
  offline = false
  const recovered = await h.data.loadJobExtras(1)
  assert.equal(recovered.logs[0].id, 5)
  assert.equal(recovered.error, '')
})
