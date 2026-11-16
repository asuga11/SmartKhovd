import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import { transform, build } from 'esbuild'
import * as React from 'react'
import * as jsx from 'react/jsx-runtime'
import { renderToStaticMarkup } from 'react-dom/server'

const compiled = await transform(await readFile(new URL('./CancelJobAction.jsx', import.meta.url), 'utf8'), { loader: 'jsx', jsx: 'automatic', format: 'esm' })
const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []

test('job cancellation requires confirmation and a nonblank reason before calling the API', async () => {
  const state = [], calls = []
  let cursor = 0
  const context = createContext({})
  const imports = {
    react: { useState(initial) { const i = cursor++; if (!(i in state)) state[i] = initial; return [state[i], value => { state[i] = value }] } },
    'react/jsx-runtime': jsx,
    '../../hooks/useAsyncAction.js': { default: () => ({ busy: false, error: '', run: fn => fn() }) },
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => new SyntheticModule(Object.keys(imports[name]), function () { for (const [key, value] of Object.entries(imports[name])) this.setExport(key, value) }, { context }))
  await module.evaluate()
  const render = () => { cursor = 0; return module.namespace.default({ task: { id: 7, title: 'Duplicate' }, onCancel: async (...args) => { calls.push(args); return { status: 'cancelled' } } }) }
  render().props.onClick()
  let root = render()
  assert.equal(calls.length, 0)
  assert.equal(nodes(root).find(node => node.type === 'button' && node.props.type === 'submit').props.disabled, true)
  root.props.onSubmit({ preventDefault() {} })
  assert.equal(calls.length, 0)
  nodes(root).find(node => node.type === 'textarea').props.onChange({ target: { value: '  Ажил давхардсан  ' } })
  root = render()
  root.props.onSubmit({ preventDefault() {} })
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(calls.length, 1)
  assert.equal(calls[0][0].id, 7)
  assert.equal(calls[0][1], 'Ажил давхардсан')
})

test('job list offers cancellation only to management for active, unconfirmed work', async () => {
  const compiled = await build({ entryPoints: [new URL('./JobTable.jsx', import.meta.url).pathname.replace(/^\/(.:\/)/, '$1')], bundle: true, write: false, format: 'esm', platform: 'node', packages: 'external', jsx: 'automatic' })
  const context = createContext({ setTimeout, clearTimeout })
  const module = new SourceTextModule(compiled.outputFiles[0].text, { context })
  const imports = { react: React, 'react/jsx-runtime': jsx }
  await module.link(name => new SyntheticModule(Object.keys(imports[name]), function () { for (const [key, value] of Object.entries(imports[name])) this.setExport(key, value) }, { context }))
  await module.evaluate()
  const render = (userRole, status, confirmed = false) => renderToStaticMarkup(React.createElement(module.namespace.default, {
    tasks: [{ id: 7, title: 'Task', status, confirmed, assignedToName: 'Ажилтан Бат' }], userRole, onCancel() {}, onOpen() {},
  }))
  assert.match(render('director', 'new'), /Ажил цуцлах/)
  assert.match(render('supporter', 'progress'), /Ажил цуцлах/)
  assert.match(render('worker', 'new'), /Ажилтан Бат/)
  for (const args of [['worker', 'new'], ['director', 'cancelled'], ['director', 'done'], ['director', 'new', true]]) {
    assert.doesNotMatch(render(...args), /Ажил цуцлах/)
  }
})
