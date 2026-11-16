import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import { transform } from 'esbuild'
import * as jsx from 'react/jsx-runtime'
import { hasFeature } from '../../utils/workspaceFeatures.js'
import * as filters from '../../utils/reportFilters.js'

const compiled = await transform(await readFile(new URL('./ReportExportPage.jsx', import.meta.url), 'utf8'), { loader: 'jsx', jsx: 'automatic', format: 'esm' })
const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []
const text = value => Array.isArray(value) ? value.map(text).join(' ') : value && typeof value === 'object' ? text(value.props?.children) : String(value ?? '')

async function page() {
  let cursor = 0
  const hooks = [], effects = [], timers = new Map(), calls = []
  let timerId = 0
  const context = createContext({ setTimeout: fn => { timers.set(++timerId, fn); return timerId }, clearTimeout: id => timers.delete(id) })
  const imports = {
    react: {
      useState(initial) {
        const index = cursor++
        if (!(index in hooks)) hooks[index] = typeof initial === 'function' ? initial() : initial
        return [hooks[index], value => { hooks[index] = typeof value === 'function' ? value(hooks[index]) : value }]
      },
      useRef(initial) { const index = cursor++; return hooks[index] ||= { current: initial } },
      useEffect(effect, deps) {
        const index = cursor++, previous = hooks[index]
        if (!previous || deps.some((value, i) => value !== previous.deps[i])) {
          effects.push(() => { previous?.cleanup?.(); hooks[index] = { deps, cleanup: effect() } })
        }
      },
    },
    'react/jsx-runtime': jsx,
    '../../utils/workspaceFeatures.js': { hasFeature },
    '../../utils/reportFilters.js': filters,
    '../../services/reportExportService.js': { reportExportService: {
      preview: (...args) => new Promise(resolve => calls.push({ args, resolve })),
    } },
    '../../hooks/useAsyncAction.js': { default: () => ({ busy: false, error: '', run: async fn => fn() }) },
    '../../components/ui/index.jsx': { Icon: () => null, Stat: () => null },
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => {
    const values = imports[name]
    return new SyntheticModule(Object.keys(values), function () { for (const [key, value] of Object.entries(values)) this.setExport(key, value) }, { context })
  })
  await module.evaluate()
  const render = () => {
    cursor = 0
    const root = module.namespace.default({ workspace: { id: 7, moduleCodes: ['REPORTS', 'JOBS', 'REQUESTS'] }, me: { role: 'worker' } })
    effects.splice(0).forEach(effect => effect())
    for (const [id, timer] of [...timers]) { timers.delete(id); timer() }
    return root
  }
  return { render, calls }
}

test('invalid report ranges clear the previous preview and do not request new data', async () => {
  const p = await page()
  p.render()
  p.calls[0].resolve({ total: 1, statusCounts: { NEW: 1 }, headings: ['Title'], rows: [['Visible report']] })
  await new Promise(resolve => setImmediate(resolve))
  let root = p.render()
  assert.match(text(root), /Visible report/)
  nodes(root).find(node => node.type === 'input' && node.props.value && node.props['aria-describedby'] === 'report-date-help').props.onChange({ target: { value: '2020-01-01' } })
  p.render()
  root = p.render()
  assert.match(text(root), /366 хоногоос хэтрэхгүй/)
  assert.doesNotMatch(text(root), /Visible report/)
  assert.equal(p.calls.length, 1)
  assert.equal(nodes(root).find(node => node.type === 'button' && node.props.type === 'submit').props.disabled, true)
})

test('a late response from old filters cannot replace the current report', async () => {
  const p = await page()
  p.render()
  let root = p.render()
  nodes(root).filter(node => node.type === 'select')[1].props.onChange({ target: { value: 'DONE' } })
  p.render()
  p.calls[1].resolve({ total: 1, statusCounts: { DONE: 1 }, headings: ['Title'], rows: [['Current completed report']] })
  await new Promise(resolve => setImmediate(resolve))
  p.calls[0].resolve({ total: 10, statusCounts: { NEW: 10 }, headings: ['Title'], rows: [['Stale report']] })
  await new Promise(resolve => setImmediate(resolve))
  root = p.render()
  assert.match(text(root), /Current completed report/)
  assert.doesNotMatch(text(root), /Stale report/)
  assert.equal(p.calls[1].args[3], 'DONE')
})
