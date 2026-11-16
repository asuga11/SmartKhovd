import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'

const source = await readFile(new URL('./reportExportService.js', import.meta.url), 'utf8')
async function exporter(exportReport) {
  let workspace = '1'
  const downloads = []
  const revoked = []
  class BlobURL {
    static createObjectURL() { return 'blob:report' }
    static revokeObjectURL(url) { revoked.push(url) }
  }
  const context = createContext({ URL: BlobURL, setTimeout: fn => fn(), document: {
    createElement: () => ({ click() { downloads.push(this.download) }, remove() {} }),
    body: { appendChild() {} },
  } })
  const api = { exportReport, activeWorkspaceId: () => workspace }
  const module = new SourceTextModule(source, { context })
  await module.link(() => new SyntheticModule(['api'], function () { this.setExport('api', api) }, { context }))
  await module.evaluate()
  return { service: module.namespace.reportExportService, downloads, revoked, switchWorkspace: id => { workspace = id } }
}

test('CSV export preserves its filename and releases the blob URL', async () => {
  const e = await exporter(async () => 'csv')
  await e.service.download('jobs', '2026-11-01', '2026-11-07')
  assert.deepEqual(e.downloads, ['jobs-2026-11-01-2026-11-07.csv'])
  assert.deepEqual(e.revoked, ['blob:report'])
})

test('a report completing after a workspace switch cannot start an old-workspace download', async () => {
  let finish
  const e = await exporter(() => new Promise(resolve => { finish = resolve }))
  const download = e.service.download('jobs', '2026-11-01', '2026-11-07')
  e.switchWorkspace('2')
  finish('old-workspace-csv')
  await assert.rejects(download, /Ажлын орчин өөрчлөгдсөн/)
  assert.deepEqual(e.downloads, [])
})
