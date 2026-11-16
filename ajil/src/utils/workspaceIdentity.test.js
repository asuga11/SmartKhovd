import { test } from 'node:test'
import assert from 'node:assert/strict'
import { workspaceIdentity } from './workspaceIdentity.js'

test('work authority belongs to the selected membership, independently of account role', () => {
  const user = { id: 1, apiRole: 'DIRECTOR', role: 'director' }
  assert.equal(workspaceIdentity(user, { workRole: 'WORKER' }).role, 'worker')
  assert.equal(workspaceIdentity(user, { workRole: 'SUPPORTER' }).apiRole, 'SUPPORTER')
  assert.equal(workspaceIdentity(user, {}).role, 'worker')
  assert.equal(workspaceIdentity(user, { workRole: 'ADMIN' }).apiRole, 'MEMBER')
  assert.equal(user.role, 'director')
})

test('platform accounts keep their separate identity', () => {
  const admin = { apiRole: 'ADMIN', role: 'admin' }
  assert.equal(workspaceIdentity(admin, { workRole: 'WORKER' }), admin)
})
