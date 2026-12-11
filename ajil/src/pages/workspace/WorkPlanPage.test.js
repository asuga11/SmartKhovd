import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import { transform } from 'esbuild'
import * as jsx from 'react/jsx-runtime'

const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []

async function component() {
  const file = new URL('./WorkPlanPage.jsx', import.meta.url)
  const compiled = await transform(await readFile(file, 'utf8'), { loader: 'jsx', jsx: 'automatic', format: 'esm' })
  const state = []
  let cursor = 0
  let effectCalled = false
  const context = createContext({})
  const values = {
    react: {
      useCallback: fn => fn,
      useEffect: fn => { if (!effectCalled) { effectCalled = true; fn() } },
      useMemo: fn => fn(),
      useState: initial => {
        const index = cursor++
        if (!(index in state)) state[index] = typeof initial === 'function' ? initial() : initial
        return [state[index], value => { state[index] = typeof value === 'function' ? value(state[index]) : value }]
      },
    },
    'react/jsx-runtime': jsx,
    '../../utils/attachments.js': { ATTACHMENT_ACCEPT: '.pdf', ATTACHMENT_HINT: 'Нэг файл 20 MB хүртэл' },
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => new SyntheticModule(Object.keys(values[name]), function () {
    for (const [key, value] of Object.entries(values[name])) this.setExport(key, value)
  }, { context }))
  await module.evaluate()
  return props => { cursor = 0; return module.namespace.default(props) }
}

test('quick entry turns one title per line into saved planned jobs', async () => {
  const render = await component()
  let saved
  const props = {
    onLoadPlans: async () => [],
    onCreatePlan: async payload => {
      saved = payload
      return { id: 12, title: payload.title, tasks: payload.tasks.map((task, id) => ({ ...task, id: id + 1, status: 'new' })) }
    },
    onUploadFile: async () => { throw new Error('Unexpected upload') },
    onOpenJob: () => {},
  }
  const initial = nodes(render(props))
  await Promise.resolve()
  await Promise.resolve()
  initial.find(node => node.type === 'input' && node.props.maxLength === 200).props.onChange({ target: { value: 'Долоо хоногийн төлөвлөгөө' } })
  nodes(render(props)).find(node => node.type === 'button' && node.props.children === 'Жагсаалтаар хурдан оруулах').props.onClick()
  nodes(render(props)).find(node => node.type === 'textarea').props.onChange({ target: { value: 'Тайлан боловсруулах\nХурлын бэлтгэл хангах\nХөтөлбөр батлах' } })
  await nodes(render(props)).find(node => node.type === 'form').props.onSubmit({ preventDefault() {} })
  assert.equal(saved.title, 'Долоо хоногийн төлөвлөгөө')
  assert.deepEqual(Array.from(saved.tasks, task => task.title), ['Тайлан боловсруулах', 'Хурлын бэлтгэл хангах', 'Хөтөлбөр батлах'])
  assert.ok(nodes(render(props)).some(node => node.type === 'option' && node.props.value === 12))
  const savedView = nodes(render(props))
  const nextPage = savedView.find(node => node.type === 'button' && node.props.children === 'Дараагийн 2 ажил')
  assert.ok(nextPage, savedView.filter(node => node.type === 'button').map(node => JSON.stringify(node.props.children)).join(' | '))
  nextPage.props.onClick()
  assert.ok(nodes(render(props)).some(node => node.type === 'span' && (Array.isArray(node.props.children) ? node.props.children.flat(Infinity).join('') : node.props.children) === '3–3 / 3 ажил'))
  const pageSource = await readFile(new URL('./WorkPlanPage.jsx', import.meta.url), 'utf8')
  assert.equal((pageSource.match(/className="grid gap-3 md:grid-cols-2"/g) || []).length, 3)
})

test('detailed entry uploads selected files to the corresponding saved task', async () => {
  const render = await component()
  let attached = null
  const file = { name: 'brief.pdf', size: 2048 }
  const props = {
    onLoadPlans: async () => [],
    onCreatePlan: async payload => ({ id: 7, title: payload.title, tasks: payload.tasks.map((task, id) => ({ id: 42 + id, ...task, status: 'new' })) }),
    onUploadFile: async (jobId, selected) => { attached = { jobId, selected }; return { files: [{ id: 99, name: selected.name }] } },
    onOpenJob: () => {},
  }
  nodes(render(props)).find(node => node.type === 'input' && node.props.placeholder?.includes('2027')).props.onChange({ target: { value: 'Сургалтын төлөвлөгөө' } })
  nodes(render(props)).find(node => node.type === 'input' && node.props.placeholder === 'Хийх ажлын нэр').props.onChange({ target: { value: 'Гарын авлага бэлтгэх' } })
  nodes(render(props)).find(node => node.type === 'input' && node.props.type === 'file').props.onChange({ target: { files: [file] } })
  assert.ok(nodes(render(props)).some(node => node.type === 'span' && String(node.props.children).startsWith('brief.pdf')))
  await nodes(render(props)).find(node => node.type === 'form').props.onSubmit({ preventDefault() {} })
  assert.deepEqual(attached, { jobId: 42, selected: file })
  assert.ok(nodes(render(props)).some(node => node.type === 'option' && node.props.value === 7))
})
