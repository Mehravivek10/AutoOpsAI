import { describe, expect, it } from 'vitest'
import { demoOverview } from '../modules/observability/overviewData'

const now = Date.parse('2026-12-26T12:00:00Z')
const overview = (range) => demoOverview(range, 'Production', now, now)
const checkCount = (buckets) => buckets.reduce((total, bucket) => total + bucket.checks, 0)

describe('demo time ranges', () => {
  it('zooms into the same history and aggregates the overlapping requests consistently', () => {
    const hourly = overview('1h')
    const daily = overview('24h')
    const start = hourly.telemetry[0].at

    expect(start).toBe('2026-12-26T11:00:00.000Z')
    expect(daily.telemetry[0].at).toBe('2026-12-25T12:00:00.000Z')
    expect(hourly.bucketSeconds).toBe(120)
    expect(daily.bucketSeconds).toBe(1800)
    expect(checkCount(hourly.telemetry)).toBe(checkCount(daily.telemetry.filter(({ at }) => at >= start)))
  })

  it('keeps the older failure spike outside the one-hour view', () => {
    const hourly = overview('1h')
    const daily = overview('24h')
    const peak = (window) => Math.max(...window.telemetry.map(({ errorRate }) => errorRate))

    expect(peak(daily)).toBeGreaterThan(peak(hourly) + 0.5)
    expect(daily.summary.uptime).toBeLessThan(hourly.summary.uptime)
  })
})
