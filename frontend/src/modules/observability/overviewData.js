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

export function demoOverview(range, environment, now) {
  const minutes = ranges.find(([key]) => range === key)[1]
  const staging = environment === 'Staging'
  const span = minutes * 60_000
  const telemetry = Array.from({ length: 33 }, (_, index) => {
    const wave = Math.sin(index * .47) * 13 + Math.cos(index * 1.22) * 7
    const spike = index > 16 && index < 21 ? (21 - index) * 14 : 0
    const mean = Math.round((staging ? 111 : 142) + wave + spike)
    return {
      at: new Date(now - span * (32 - index) / 32).toISOString(),
      mean, p50: mean - 11, p95: mean + 39 + spike, p99: mean + 78 + spike,
      checks: (staging ? 610 : 2480) + Math.round(wave * 18) - spike * 2,
      errorRate: +(.08 + spike / 85 + (wave + 24) / 130).toFixed(2),
    }
  })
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
    to: new Date(now).toISOString(), bucketSeconds: minutes * 60 / 32, telemetry, uptime, endpoints,
    summary: { uptime: staging ? 99.95 : 99.98, averageLatency: staging ? 111 : 142, incidents: 1, checksPerMinute: staging ? 610 : 2480 },
  }
}
