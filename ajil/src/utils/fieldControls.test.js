import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement as h, Fragment } from 'react'
import { connectFieldControl, findFieldControl } from './fieldControls.js'

test('field connects the actual input when help text and actions are siblings', () => {
  const children = [h('select', { key: 'input' }), h('p', { key: 'help' }, 'Help'), h('button', { key: 'action' }, 'Add')]
  const result = connectFieldControl(children, { id: 'category', required: true, 'aria-describedby': 'category-hint' })
  assert.equal(findFieldControl(result).props.id, 'category')
  assert.equal(findFieldControl(result).props.required, true)
  assert.equal(findFieldControl(result).props['aria-describedby'], 'category-hint')
  assert.equal(result[1].props.id, undefined)
  assert.equal(result[2].props.required, undefined)
})
test('nested controls keep their own id, disabled state and existing descriptions', () => {
  const children = h(Fragment, null, h('div', null, h('input', { id: 'existing', disabled: true, 'aria-invalid': true, 'aria-describedby': 'existing-help' })))
  const control = findFieldControl(connectFieldControl(children, { id: 'generated', 'aria-describedby': 'field-error' }))
  assert.equal(control.props.id, 'existing')
  assert.equal(control.props.disabled, true)
  assert.equal(control.props['aria-invalid'], true)
  assert.equal(control.props['aria-describedby'], 'existing-help field-error')
})
