import test from 'node:test'
import assert from 'node:assert/strict'
import { formatDisplayDate } from './dates.js'
test('display dates keep date-only values and provide a stable readable format', () => {
  assert.equal(formatDisplayDate('2026-11-06'), '2026.11.06')
  assert.equal(formatDisplayDate(new Date(2026,10,6,9,5), true), '2026.11.06 09:05')
})
test('empty and invalid dates have an explicit placeholder', () => {
  assert.equal(formatDisplayDate(null), '—')
  assert.equal(formatDisplayDate('invalid'), '—')
})
