const metricTones = {
  AVAILABILITY: 'volume',
  ERROR_RATE: 'errors',
  LATENCY: 'latency',
  RESPONSE_TIME: 'latency',
}

export function metricColor(chart, metricType) {
  return chart[metricTones[metricType] || 'tail']
}
