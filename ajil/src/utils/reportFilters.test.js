import { test } from 'node:test'
import assert from 'node:assert/strict'
import { reportPeriod, reportRange } from './reportFilters.js'

test('report periods retain inclusive calendar days across months and leap years', () => {
  assert.deepEqual(reportPeriod('7days', new Date(2026, 0, 3)), { from: '2025-12-28', to: '2026-01-03' })
  assert.deepEqual(reportPeriod('previousMonth', new Date(2024, 2, 31)), { from: '2024-02-01', to: '2024-02-29' })
  assert.deepEqual(reportPeriod('year', new Date(2024, 11, 31)), { from: '2024-01-01', to: '2024-12-31' })
  assert.equal(reportRange('2024-01-01', '2024-12-31').days, 366)
  assert.equal(reportRange('2024-01-01', '2024-12-31').error, '')
})

test('report validation rejects invalid days, reversed dates and oversized ranges', () => {
  for (const dates of [['', '2026-11-08'], ['2026-02-29', '2026-03-01'], ['2026-11-08', '2026-11-07'], ['2024-01-01', '2025-01-01'], ['2026-01-01', '9999-12-31']]) {
    assert.ok(reportRange(...dates).error, dates.join('..'))
  }
  assert.equal(reportRange('2026-11-08', '2026-11-08').days, 1)
})
