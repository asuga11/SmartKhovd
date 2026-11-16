import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { build } from 'esbuild'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import * as React from 'react'
import * as jsx from 'react/jsx-runtime'

const compiled = await build({ entryPoints: [fileURLToPath(new URL('./DashboardPage.jsx', import.meta.url))], bundle: true, write: false, format: 'esm', platform: 'node', packages: 'external', jsx: 'automatic' })
const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []

test('recent job rows open their own details directly and title buttons do not trigger a second navigation', async () => {
  const context = createContext({})
  const module = new SourceTextModule(compiled.outputFiles[0].text, { context })
  const imports = {
    react: { ...React, useMemo: fn => fn(), useState: initial => [initial, () => {}] },
    'react/jsx-runtime': jsx,
  }
  await module.link(name => new SyntheticModule(Object.keys(imports[name]), function () { for (const [key, value] of Object.entries(imports[name])) this.setExport(key, value) }, { context }))
  await module.evaluate()
  const opened = [], navigation = []
  const task = { id: 7, title: 'Recent task', status: 'new', assignee: 1 }
  const root = module.namespace.default({ me: { id: 1, role: 'worker' }, tasks: [task], go: tab => navigation.push(tab), onOpen: job => opened.push(job) })
  const row = nodes(root).find(node => node.type === 'tr' && node.props.onClick)
  assert.ok(row)
  row.props.onClick()
  assert.deepEqual(opened, [task])
  assert.deepEqual(navigation, [])
  opened.length = 0
  let stopped = false
  const button = nodes(row).find(node => node.type === 'button')
  button.props.onClick({ stopPropagation() { stopped = true } })
  assert.equal(stopped, true)
  assert.deepEqual(opened, [task])
  assert.equal(button.props['aria-label'], 'Recent task — дэлгэрэнгүй')
})
