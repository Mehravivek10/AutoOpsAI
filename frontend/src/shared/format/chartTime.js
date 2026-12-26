const dayMs = 86_400_000
const time = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit' })
const date = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric' })
const dateAndTime = new Intl.DateTimeFormat(undefined, {
  month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit',
})

export const chartTimestamp = new Intl.DateTimeFormat(undefined, {
  dateStyle: 'medium', timeStyle: 'short',
}).format

export function chartTimeAxis(from, to) {
  if (to - from > dayMs) return date.format
  if (new Date(from).toDateString() !== new Date(to).toDateString()) return dateAndTime.format
  return time.format
}
