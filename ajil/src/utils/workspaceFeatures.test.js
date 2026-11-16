import { test } from 'node:test'
import assert from 'node:assert/strict'
import { WORKSPACE_FEATURES, toggleFeature, hasFeature } from './workspaceFeatures.js'
import { navFor } from './navigation.js'

test('every service can be toggled independently without changing any other choice', () => {
  for (const feature of WORKSPACE_FEATURES) {
    assert.deepEqual(toggleFeature([], feature, true), [feature])
    assert.deepEqual(toggleFeature([feature], feature, false), [])
    assert.deepEqual(toggleFeature(WORKSPACE_FEATURES, feature, false).sort(), WORKSPACE_FEATURES.filter(code => code !== feature).sort())
  }
  assert.deepEqual(toggleFeature(['REPORTS'], 'REQUESTS', true), ['REPORTS', 'REQUESTS'])
})

test('customer navigation only exposes the enabled workspace features', () => {
  const keys = codes => navFor('director', 'ORG_OWNER', false, 'ORGANIZATION', codes).map(item => item[0])
  assert.deepEqual(keys([]), ['home', 'me'])
  assert.equal(keys(['JOBS']).includes('tasks'), true)
  assert.equal(keys(['JOBS']).includes('req'), false)
  assert.equal(keys(['JOBS']).includes('members'), false)
  assert.equal(keys(['MEMBERS']).includes('members'), true)
  assert.equal(keys(['DEPARTMENTS']).includes('organization-departments'), true)
  assert.equal(keys(WORKSPACE_FEATURES).includes('organization-overview'), true)
  assert.equal(hasFeature(undefined, 'JOBS'), true)
  assert.equal(hasFeature([], 'JOBS'), false)
  assert.equal(navFor('admin', null, true, null, []).length, 4)
})
