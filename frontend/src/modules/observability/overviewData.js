export const ranges = [
  ['15m', 15], ['1h', 60], ['24h', 1440], ['7d', 10080], ['30d', 43200],
]

const demoEndpoints = [
  ['Payments API', 'https://api.example.com/v1/payments', 'POST', 'US-East', 'up', 128, 100, 82],
  ['Auth Gateway', 'https://auth.example.com/health', 'GET', 'EU-Central', 'up', 91, 100, 71],
  ['Inventory Service', 'https://api.example.com/v1/inventory', 'GET', 'US-East', 'degraded', 368, 99.82, 24],
  ['Public Website', 'https://www.example.com', 'HEAD', 'AP-South', 'up', 104, 100, 93],
  ['Webhook Ingest', 'https://hooks.example.com/v2/ingest', 'POST', 'EU-Central', 'up', 164, 99.99, 57],
  ['Order History', 'https://api.example.com/v1/orders', 'GET', 'AP-South', 'up', 152, 100, 110],
]

const minuteMs = 60_000
const demoBucketMinutes = { '15m': 1, '1h': 2, '24h': 30, '7d': 240, '30d': 1440 }

function demoSample(at, staging, incidentAt) {
  const minute = at / minuteMs
  const daily = Math.sin((minute / 1440) * 2 * Math.PI)
  const variation = Math.sin(minute / 19) + 0.5 * Math.sin(minute / 3)
  const incident = Math.max(0, 1 - Math.abs(at - incidentAt) / (35 * minuteMs))
  const checks = Math.round((staging ? 610 : 2480) * (1 + daily * 0.18 + variation * 0.06 - incident * 0.24))
  const latency = Math.round((staging ? 111 : 142) + 13 * daily + 8 * variation + 115 * incident)
  const failures = Math.round(checks * (0.0001 + incident * 0.023 + 0.0004 * Math.max(0, variation)))
  return { checks, latency, failures }
}

function percentile(sorted, fraction) {
  const index = (sorted.length - 1) * fraction
  const lower = Math.floor(index)
  return sorted[lower] + (sorted[Math.ceil(index)] - sorted[lower]) * (index - lower)
}

export function demoOverview(range, environment, now, demoStartedAt) {
  const minutes = ranges.find(([key]) => range === key)[1]
  const staging = environment === 'Staging'
  const end = Math.floor(now / minuteMs) * minuteMs
  const start = end - minutes * minuteMs
  const bucketMs = demoBucketMinutes[range] * minuteMs
  const incidentAt = demoStartedAt - 6 * 60 * minuteMs
  const telemetry = []
  let allChecks = 0
  let allFailures = 0
  let allLatency = 0

  // A given minute always yields the same sample across the available windows.
  for (let from = start; from < end;) {
    const to = Math.min((Math.floor(from / bucketMs) + 1) * bucketMs, end)
    const latencies = []
    let checks = 0
    let failures = 0
    let latency = 0
    for (let at = from; at < to; at += minuteMs) {
      const sample = demoSample(at, staging, incidentAt)
      checks += sample.checks
      failures += sample.failures
      latency += sample.latency
      latencies.push(sample.latency)
    }
    latencies.sort((a, b) => a - b)
    telemetry.push({
      at: new Date(from).toISOString(),
      mean: latency / latencies.length,
      p50: percentile(latencies, 0.50),
      p95: percentile(latencies, 0.95),
      p99: percentile(latencies, 0.99),
      checks,
      errorRate: 100 * failures / checks,
    })
    allChecks += checks
    allFailures += failures
    allLatency += latency
    from = to
  }
  const midnight = new Date(now).setUTCHours(0, 0, 0, 0)
  const uptime = Array.from({ length: 30 }, (_, index) => ({
    at: new Date(midnight - (29 - index) * 86400000).toISOString(),
    uptime: index === 10 ? 0 : index === 21 || index === 27 ? 99.7 : 100,
    checks: 2100,
  }))
  const endpoints = demoEndpoints.map(([name, url, method, region, status, latency, percent, sslDays], index) => ({
    id: String(index), name, url: staging ? url.replace('https://', 'https://staging.') : url, method, region,
    status, latency: staging ? latency - 15 : latency, uptime: percent, sslDays,
    checked: new Date(now - (12 + index * 5) * 1000).toISOString(),
    openedAt: status === 'degraded' ? new Date(now - 18 * 60_000).toISOString() : null,
    issue: status === 'degraded' ? 'Elevated response latency on inventory requests.' : null,
  }))
  return {
    to: new Date(end).toISOString(), bucketSeconds: bucketMs / 1000, telemetry, uptime, endpoints,
    summary: {
      uptime: 100 * (1 - allFailures / allChecks),
      averageLatency: allLatency / minutes,
      incidents: endpoints.filter(({ status }) => status === 'down' || status === 'degraded').length,
      checksPerMinute: allChecks / minutes,
    },
  }
}
