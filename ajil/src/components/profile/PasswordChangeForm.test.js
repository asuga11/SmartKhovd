import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import { transform } from 'esbuild'
import * as jsx from 'react/jsx-runtime'

const compiled = await transform(await readFile(new URL('./PasswordChangeForm.jsx', import.meta.url), 'utf8'), { loader: 'jsx', jsx: 'automatic', format: 'esm' })
const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []
const text = value => Array.isArray(value) ? value.map(text).join(' ') : value && typeof value === 'object' ? text(value.props?.children) : String(value ?? '')

async function form(changePassword) {
  const states = []
  let cursor = 0
  const action = { busy: false, error: '', async run(fn) { try { return await fn() } catch (error) { this.error = error.message } } }
  const context = createContext({ TextEncoder })
  const imports = {
    react: {
      useState(initial) { const index = cursor++; if (!(index in states)) states[index] = initial; return [states[index], value => { states[index] = value }] },
      useRef(initial) { const index = cursor++; if (!(index in states)) states[index] = { current: initial }; return states[index] },
    },
    'react/jsx-runtime': jsx,
    '../ui/index.jsx': { Button: 'button', Field: 'div' },
    '../../services/apiClient.js': { api: { changePassword } },
    '../../hooks/useAsyncAction.js': { default: () => action },
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => new SyntheticModule(Object.keys(imports[name]), function () { for (const [key, value] of Object.entries(imports[name])) this.setExport(key, value) }, { context }))
  await module.evaluate()
  const render = () => { cursor = 0; return module.namespace.default() }
  const fill = (index, value) => nodes(render()).filter(node => node.type === 'input')[index].props.onChange({ target: { value } })
  const submit = async () => {
    let pending
    const original = action.run
    action.run = fn => { pending = original.call(action, fn); return pending }
    nodes(render()).find(node => node.type === 'form').props.onSubmit({ preventDefault() {} })
    await pending
    action.run = original
  }
  return { render, fill, submit }
}

test('password form requires eight characters and matching confirmation before submitting', async () => {
  const calls = []
  const f = await form(async (...args) => { calls.push(args); return true })
  f.fill(0, 'old pass')
  f.fill(1, '1234567'); f.fill(2, '1234567')
  await f.submit(); assert.equal(calls.length, 0)
  f.fill(1, '12345678'); f.fill(2, 'mismatch')
  await f.submit(); assert.equal(calls.length, 0)
  f.fill(1, 'а'.repeat(37)); f.fill(2, 'а'.repeat(37))
  await f.submit(); assert.equal(calls.length, 0)
  f.fill(1, 'newpass8'); f.fill(2, 'newpass8')
  await f.submit()
  assert.deepEqual(calls, [['old pass', 'newpass8']])
  assert.ok(nodes(f.render()).filter(node => node.type === 'input').every(node => node.props.value === ''))
  assert.match(text(f.render()), /Нууц үг амжилттай солигдлоо/)
})

test('incorrect current password keeps the form open without claiming success', async () => {
  const f = await form(async () => { throw new Error('Одоогийн нууц үг буруу байна.') })
  f.fill(0, 'wrong'); f.fill(1, 'newpass8'); f.fill(2, 'newpass8')
  await f.submit()
  assert.match(text(f.render()), /Одоогийн нууц үг буруу байна/)
  assert.doesNotMatch(text(f.render()), /Нууц үг амжилттай солигдлоо/)
  assert.equal(nodes(f.render()).filter(node => node.type === 'input')[1].props.value, 'newpass8')
})
