import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import { transform } from 'esbuild'
import * as jsx from 'react/jsx-runtime'
import { hasFeature } from '../../utils/workspaceFeatures.js'
import { canUseMembersPage } from '../../utils/navigation.js'

const source = await readFile(new URL('./MembersPage.jsx', import.meta.url), 'utf8')
const compiled = await transform(source, { loader: 'jsx', jsx: 'automatic', format: 'esm' })
const props = { workspaceId: 7, workspace: { id: 7, name: 'Test club', type: 'CLUB', role: 'CLUB_ADMIN', workRole: 'WORKER', moduleCodes: ['MEMBERS', 'DEPARTMENTS'] }, me: { role: 'worker', apiRole: 'WORKER' } }

async function page({ memberProfiles, organizationDepartments }) {
  const state = [], effects = []
  let cursor = 0
  const UserTable = () => null
  const context = createContext({})
  const imports = {
    react: {
      useState: initial => {
        const index = cursor++
        if (!(index in state)) state[index] = typeof initial === 'function' ? initial() : initial
        return [state[index], value => { state[index] = typeof value === 'function' ? value(state[index]) : value }]
      },
      useEffect: effect => { effects.push(effect) },
    },
    'react/jsx-runtime': jsx,
    '../../components/users/UserTable.jsx': { default: UserTable },
    '../../services/apiClient.js': { api: { memberProfiles, organizationDepartments } },
    '../../utils/workspaceFeatures.js': { hasFeature },
    '../../utils/navigation.js': { canUseMembersPage },
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => {
    const exports = imports[name]
    return new SyntheticModule(Object.keys(exports), function () { for (const [key, value] of Object.entries(exports)) this.setExport(key, value) }, { context })
  })
  await module.evaluate()
  const render = () => { cursor = 0; return module.namespace.default(props) }
  render()
  effects.splice(0).forEach(effect => effect())
  await new Promise(resolve => setImmediate(resolve))
  return { root: render(), UserTable }
}
const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []
const text = value => Array.isArray(value) ? value.map(text).join(' ') : value && typeof value === 'object' ? text(value.props?.children) : String(value ?? '')

test('department lookup failure leaves member management available and preserves department selection', async () => {
  const p = await page({ memberProfiles: async () => [{ id: 1, fullName: 'Club member' }], organizationDepartments: async () => { throw new Error('Department offline') } })
  const tree = nodes(p.root)
  const table = tree.find(node => node.type === p.UserTable)
  assert.ok(table)
  assert.equal(table.props.users.length, 1)
  assert.equal(table.props.departmentsDisabled, true)
  assert.equal(tree.find(node => node.type === 'fieldset').props.disabled, false)
  assert.match(text(p.root), /Хэлтсийн жагсаалт ачаалсангүй/)
})

test('member lookup failure shows a retry instead of an editable empty member list', async () => {
  const p = await page({ memberProfiles: async () => { throw new Error('Member offline') }, organizationDepartments: async () => [] })
  assert.equal(nodes(p.root).some(node => node.type === p.UserTable), false)
  assert.match(text(p.root), /Member offline/)
  assert.match(text(p.root), /Дахин ачаалах/)
})
