import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import { transform } from 'esbuild'
import * as jsx from 'react/jsx-runtime'

const compiled = await transform(await readFile(new URL('./OrganizationDepartmentsPage.jsx', import.meta.url), 'utf8'), { loader: 'jsx', jsx: 'automatic', format: 'esm' })
const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []
const text = value => Array.isArray(value) ? value.map(text).join(' ') : value && typeof value === 'object' ? text(value.props?.children) : String(value ?? '')

for (const legacy of [false, true]) test(legacy ? 'an old backend cannot falsely report saving an unsupported manager heading' : 'management can type and save a manager name even if the optional member lookup fails', async () => {
  const states = [], effects = []
  let cursor = 0, saved
  const context = createContext({ window: { dispatchEvent() {} }, Event: class {} })
  const imports = {
    react: {
      useState(initial) { const index = cursor++; if (!(index in states)) states[index] = initial; return [states[index], value => { states[index] = typeof value === 'function' ? value(states[index]) : value }] },
      useEffect: fn => effects.push(fn),
    },
    'react/jsx-runtime': jsx,
    '../../components/ui/index.jsx': { Field: () => null },
    '../../services/apiClient.js': { api: {
      organizationDepartments: async () => [{ id: 1, code: 'HR', name: 'Хүний нөөц', managerName: 'Өмнөх удирдлага', managerUserId: 9, isActive: true }],
      departmentManagers: async () => { throw new Error('Offline') },
      updateOrganizationDepartment: async (workspace, id, body) => { saved = { workspace, id, body }; return legacy ? { id, code: body.code, name: body.name, managerName: 'Өмнөх удирдлага' } : { id, ...body } },
    } },
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => new SyntheticModule(Object.keys(imports[name]), function () { for (const [key, value] of Object.entries(imports[name])) this.setExport(key, value) }, { context }))
  await module.evaluate()
  const render = () => { cursor = 0; return module.namespace.default({ workspace: { id: 7, type: 'ORGANIZATION' }, canManage: true }) }
  render(); effects.splice(0).forEach(fn => fn())
  await new Promise(resolve => setImmediate(resolve))
  nodes(render()).find(node => node.type === 'button' && text(node) === 'Засах').props.onClick()
  const input = nodes(render()).find(node => node.type === 'input' && node.props.placeholder === 'Удирдлагын овог, нэр')
  assert.equal(input.props.value, 'Өмнөх удирдлага')
  input.props.onChange({ target: { value: '  Шинэ удирдлага  ' } })
  const titleInput = nodes(render()).find(node => node.type === 'input' && node.props.placeholder === 'Жишээ: Захирал, Хэлтсийн дарга')
  titleInput.props.onChange({ target: { value: '  Захирал  ' } })
  await nodes(render()).find(node => node.type === 'form').props.onSubmit({ preventDefault() {} })
  assert.equal(saved.workspace, 7)
  assert.equal(saved.id, 1)
  assert.equal(saved.body.managerName, 'Шинэ удирдлага')
  assert.equal(saved.body.managerUserId, null)
  assert.equal(saved.body.managerTitle, 'Захирал')
  if (legacy) {
    assert.match(text(render()), /V31\/V32/)
    assert.ok(nodes(render()).some(node => node.type === 'form'))
    assert.doesNotMatch(text(render()), /Хэлтсийн мэдээлэл хадгаллаа/)
    return
  }
  assert.match(text(render()), /Шинэ удирдлага/)
  assert.ok(nodes(render()).some(node => node.type === 'dt' && text(node) === 'Захирал'))
})

test('ordinary members can load departments without requesting management-only data or seeing edit controls', async () => {
  const states = [], effects = [], calls = []
  let cursor = 0
  const context = createContext({})
  const imports = {
    react: {
      useState(initial) { const index = cursor++; if (!(index in states)) states[index] = initial; return [states[index], value => { states[index] = typeof value === 'function' ? value(states[index]) : value }] },
      useEffect: fn => effects.push(fn),
    },
    'react/jsx-runtime': jsx,
    '../../components/ui/index.jsx': { Field: () => null },
    '../../services/apiClient.js': { api: {
      organizationDepartments: async id => { calls.push(['departments', id]); return [{ id: 1, name: 'Хүний нөөц', code: 'HR', isActive: true }] },
      departmentManagers: async () => { calls.push(['managers']); throw new Error('Management-only API') },
    } },
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => new SyntheticModule(Object.keys(imports[name]), function () { for (const [key, value] of Object.entries(imports[name])) this.setExport(key, value) }, { context }))
  await module.evaluate()
  const render = () => { cursor = 0; return module.namespace.default({ workspace: { id: 7, name: 'Organization', type: 'ORGANIZATION' }, canManage: false, initialCreate: true }) }
  render()
  effects.splice(0).forEach(fn => fn())
  await new Promise(resolve => setImmediate(resolve))
  const root = render()
  assert.deepEqual(calls, [['departments', 7]])
  assert.match(text(root), /Хүний нөөц/)
  assert.doesNotMatch(text(root), /удирдах эрхгүй/)
  assert.equal(nodes(root).some(node => node.type === 'form'), false)
  assert.equal(nodes(root).some(node => node.type === 'button' && /Хэлтэс үүсгэх|Засах|Устгах/.test(text(node))), false)
})
