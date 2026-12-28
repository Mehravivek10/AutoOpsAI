import { expect, it } from 'vitest'
import { chartTimeAxis } from '../shared/format/chartTime'

it('uses calendar dates instead of clock times for multi-day monitoring ranges', () => {
  const from = new Date(2026, 11, 19, 12).getTime()
  const to = new Date(2026, 11, 26, 12).getTime()
  const expectedDate = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric' }).format(to)
  expect(chartTimeAxis(from, to)(to)).toBe(expectedDate)
})
