import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
import { transform } from 'esbuild'
import * as jsx from 'react/jsx-runtime'

const nodes = value => Array.isArray(value) ? value.flatMap(nodes) : value && typeof value === 'object' ? [value, ...nodes(value.props?.children)] : []
async function component(file, imports = {}) {
  const compiled = await transform(await readFile(new URL(file, import.meta.url), 'utf8'), { loader: 'jsx', jsx: 'automatic', format: 'esm' })
  const state = []
  let cursor = 0
  const context = createContext({})
  const values = {
    react: {
      useId: () => 'assignee',
      useMemo: fn => fn(),
      useRef: () => ({ current: null }),
      useState: initial => {
        const index = cursor++
        if (!(index in state)) state[index] = typeof initial === 'function' ? initial() : initial
        return [state[index], value => { state[index] = typeof value === 'function' ? value(state[index]) : value }]
      },
    },
    'react/jsx-runtime': jsx,
    ...imports,
  }
  const module = new SourceTextModule(compiled.code, { context })
  await module.link(name => new SyntheticModule(Object.keys(values[name]), function () {
    for (const [key, value] of Object.entries(values[name])) this.setExport(key, value)
  }, { context }))
  await module.evaluate()
  return Object.assign(props => { cursor = 0; return module.namespace.default(props) }, { exports: module.namespace })
}

test('assignee search matches contact and employment fields while preserving the selected member', async () => {
  const render = await component('./AssigneeSelect.jsx')
  const users = [
    { id: 1, fullName: 'Бат', phone: '99112233', departmentName: 'Санхүү', position: 'Нягтлан' },
    { id: 2, fullName: 'Саруул', email: 'teacher@example.com', departmentName: 'Сургалт' },
    { id: 3, fullName: 'Inactive', isActive: false },
  ]
  let selected
  const props = { users, value: '1', onChange: event => { selected = event.target.value } }
  for (const term of ['9911', 'санхүү', 'нягтлан']) {
    nodes(render(props)).find(node => node.type === 'input').props.onChange({ target: { value: term } })
    const options = nodes(render(props)).filter(node => node.type === 'option' && node.props.value)
    assert.deepEqual(options.map(node => node.props.value), [1])
  }
  nodes(render(props)).find(node => node.type === 'input').props.onChange({ target: { value: 'teacher@' } })
  const filtered = nodes(render(props))
  assert.deepEqual(filtered.filter(node => node.type === 'option' && node.props.value).map(node => node.props.value), [1, 2])
  filtered.find(node => node.type === 'select').props.onChange({ target: { value: '2' } })
  assert.equal(selected, '2')
})

test('public job creation requires one selected assignee and submits the public flag', async () => {
  const AssigneeSelect = () => null
  const multi = await component('./MultiAssigneeSelect.jsx')
  const render = await component('./JobForm.jsx', {
    '../ui/index.jsx': { Button: 'button', Field: 'div' },
    '../../utils/dates.js': { localDateInput: () => '2026-11-09' },
    '../../utils/attachments.js': { ATTACHMENT_ACCEPT: '', ATTACHMENT_HINT: '' },
    './AssigneeSelect.jsx': { default: AssigneeSelect },
    './MultiAssigneeSelect.jsx': { default: () => null, assignmentRecipients: multi.exports.assignmentRecipients },
  })
  let saved
  const props = { users: [{ id: 2, fullName: 'Responsible' }], onSave: async payload => { saved = payload; return true } }
  nodes(render(props)).find(node => node.type === 'input' && node.props.maxLength === 200).props.onChange({ target: { value: 'Shared work' } })
  nodes(render(props)).find(node => node.type === 'input' && node.props.type === 'checkbox').props.onChange({ target: { checked: true } })
  assert.equal(nodes(render(props)).find(node => node.type === 'button' && node.props.type === 'submit').props.disabled, true)
  await render(props).props.onSubmit({ preventDefault() {} })
  assert.equal(saved, undefined)
  nodes(render(props)).find(node => node.type === AssigneeSelect).props.onChange({ target: { value: '2' } })
  await render(props).props.onSubmit({ preventDefault() {} })
  assert.equal(saved.assignedTo, 2)
  assert.equal(saved.isPublic, true)
  assert.equal(saved.title, 'Shared work')
})

test('department and direct member selections deduplicate recipients and keep search selections', async () => {
  const render = await component('./MultiAssigneeSelect.jsx')
  const users = [
    { id: 1, fullName: 'Accountant', departmentId: 10, departmentName: 'Finance' },
    { id: 2, fullName: 'Analyst', departmentId: 10, departmentName: 'Finance' },
    { id: 3, fullName: 'Teacher', departmentId: 20, departmentName: 'Teaching' },
    { id: 4, fullName: 'Inactive', departmentId: 10, isActive: false },
  ]
  const props = { users, departments: [{ id: 10, name: 'Finance' }, { id: 20, name: 'Teaching' }], selectedUserIds: [1, 3], selectedDepartmentIds: [], onUsersChange: ids => { props.selectedUserIds = ids }, onDepartmentsChange: ids => { props.selectedDepartmentIds = ids } }
  // Select Finance: member 1 was already individually selected, so the union still has three people.
  nodes(render(props)).find(node => node.type === 'input' && node.props.type === 'checkbox').props.onChange()
  assert.deepEqual(Array.from(props.selectedDepartmentIds), [10])
  assert.deepEqual(Array.from(render.exports.assignmentRecipients(users, props.selectedUserIds, props.selectedDepartmentIds), user => user.id), [1, 2, 3])
  const checkboxes = nodes(render(props)).filter(node => node.type === 'input' && node.props.type === 'checkbox')
  assert.equal(checkboxes[2].props.checked, true)
  assert.equal(checkboxes[2].props.disabled, true)
  nodes(render(props)).find(node => node.type === 'input' && node.props.type === 'search').props.onChange({ target: { value: 'Teacher' } })
  assert.equal(nodes(render(props)).filter(node => node.type === 'input' && node.props.type === 'checkbox').length, 3)
  assert.equal(props.selectedUserIds.length, 2)
})

test('bulk job form submits department and member selections and clears the single request link', async () => {
  const AssigneeSelect = () => null, MultiAssigneeSelect = () => null
  const multi = await component('./MultiAssigneeSelect.jsx')
  const render = await component('./JobForm.jsx', {
    '../ui/index.jsx': { Button: 'button', Field: 'div' },
    '../../utils/dates.js': { localDateInput: () => '2026-11-09' },
    '../../utils/attachments.js': { ATTACHMENT_ACCEPT: '', ATTACHMENT_HINT: '' },
    './AssigneeSelect.jsx': { default: AssigneeSelect },
    './MultiAssigneeSelect.jsx': { default: MultiAssigneeSelect, assignmentRecipients: multi.exports.assignmentRecipients },
  })
  let saved
  const props = { users: [{ id: 1, departmentId: 10 }, { id: 2, departmentId: 20 }], assignmentDepartments: [{ id: 10, name: 'Finance' }], onSave: async payload => { saved = payload; return true } }
  nodes(render(props)).find(node => node.type === 'input' && node.props.maxLength === 200).props.onChange({ target: { value: 'Team work' } })
  nodes(render(props)).find(node => node.type === 'select' && node.props.value === 'single').props.onChange({ target: { value: 'multiple' } })
  await render(props).props.onSubmit({ preventDefault() {} })
  assert.equal(saved, undefined)
  let picker = nodes(render(props)).find(node => node.type === MultiAssigneeSelect)
  picker.props.onDepartmentsChange([10]); picker.props.onUsersChange([2])
  await render(props).props.onSubmit({ preventDefault() {} })
  assert.equal(saved.assignmentMode, 'multiple')
  assert.deepEqual(Array.from(saved.assignedDepartmentIds), [10])
  assert.deepEqual(Array.from(saved.assignedUserIds), [2])
  assert.equal(saved.assignedTo, null)
  assert.equal(saved.requestId, null)
})
