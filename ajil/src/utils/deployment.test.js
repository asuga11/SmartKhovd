import { test } from 'node:test'
import assert from 'node:assert/strict'
import { isAllowedDeploymentHost } from './deployment.js'

test('production frontend only runs on the configured server IP', () => {
  assert.equal(isAllowedDeploymentHost('167.86.123.165', true), true)
  for (const host of ['localhost', '127.0.0.1', '10.1.3.66', '167.86.123.166', 'example.com', '167.86.123.165.example.com']) {
    assert.equal(isAllowedDeploymentHost(host, true), false)
  }
  assert.equal(isAllowedDeploymentHost('localhost', false), true)
})
