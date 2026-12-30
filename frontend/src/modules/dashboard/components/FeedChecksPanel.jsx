import { useState } from 'react'
import {
  Alert, Box, Button, Card, CardContent, Chip, Dialog, DialogActions, DialogContent,
  DialogTitle, Stack, Typography,
} from '@mui/material'
import BusinessImpactPanel from './BusinessImpactPanel'
import FeedCheckFields from '../../resource/components/FeedCheckFields'
import { emptyChecks } from '../../resource/feedChecks'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'
import ApiClient from '../../../services/api/ApiClient'

const time = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'medium' })
const changes = { OPENED: 'Failure started', UPDATED: 'Failure changed', RECOVERED: 'Recovered' }
const statusLabels = {
  FRESH: 'Fresh', STALE: 'Stale', UNKNOWN: 'Unknown', NOT_CONFIGURED: 'Off', PASS: 'Passed', FAIL: 'Failed',
}
const valueFormat = new Intl.NumberFormat(undefined, { maximumFractionDigits: 3 })

function CheckStatus({ label, value, color = 'default', detail }) {
  return (
    <Box sx={{ flex: '1 1 185px', border: '1px solid', borderColor: 'divider', borderRadius: 1.5, p: 1.5 }}>
      <Stack direction="row" spacing={1} alignItems="center" justifyContent="space-between">
        <Typography fontWeight={700}>{label}</Typography>
        <Chip label={value} size="small" color={color} />
      </Stack>
      {detail && <Typography variant="caption" color="text.secondary" display="block" mt={1}>{detail}</Typography>}
    </Box>
  )
}

function issueList(issues) {
  return issues.map(({ code, path, message }) => (
    <Typography key={code + (path ?? '')} variant="body2" sx={{ overflowWrap: 'anywhere' }}>
      {path && <><Box component="code" sx={{ fontSize: 'inherit' }}>{path}</Box>{' · '}</>}{message}
    </Typography>
  ))
}

export default function FeedChecksPanel({ resource, view, onSaved, onImpactSaved }) {
  const [draft, setDraft] = useState(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const state = view?.state
  const result = state?.latest
  const checks = resource.feedChecks
  const poll = result?.httpStatus ? `HTTP ${result.httpStatus} · ${result.latencyMs} ms` : 'No HTTP response'
  const freshness = result?.sourceFreshness ?? (checks?.freshness ? 'UNKNOWN' : 'NOT_CONFIGURED')
  const fields = result?.fieldStatus ?? (checks?.fields?.length ? 'UNKNOWN' : 'NOT_CONFIGURED')
  const values = Object.entries(state?.lastGoodValues || {})

  async function save(event) {
    event.preventDefault()
    setSaving(true)
    setError('')
    try {
      const { data } = await ApiClient.put(`${API_ENDPOINTS.RESOURCES}/${resource.id}`, { feedChecks: draft })
      onSaved(data.data)
      setDraft(null)
    } catch (err) {
      setError(err.response?.data?.error || 'Unable to save the checks. Try again.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Card variant="outlined">
      <CardContent sx={{ p: { xs: 2, md: 3 } }}>
        <Stack spacing={2}>
          <Stack direction="row" alignItems="center" justifyContent="space-between" flexWrap="wrap" gap={1}>
            <Typography variant="h3">Feed checks</Typography>
            <Button variant="outlined" onClick={() => { setError(''); setDraft(checks ?? emptyChecks) }}>Edit checks</Button>
          </Stack>
          {!checks && <Typography color="text.secondary" variant="body2">Configure a source timestamp or required fields to start checking this feed.</Typography>}
          {checks && (
            <>
              {resource.status !== 'ACTIVE' && <Alert severity="info">Monitoring paused. Showing the last observed check.</Alert>}
              {resource.status === 'ACTIVE' && !result && <Typography variant="body2">Waiting for the next poll.</Typography>}
              <Stack direction="row" flexWrap="wrap" gap={1}>
                <CheckStatus label="Response" value={result ? poll : 'Pending'} color={result && (!result.reachable || result.httpStatus >= 300) ? 'error' : 'default'}
                  detail={result ? 'Fetched ' + time.format(new Date(result.observedAt)) : ''} />
                <CheckStatus label="Source freshness" value={statusLabels[freshness]}
                  color={freshness === 'STALE' ? 'error' : freshness === 'FRESH' ? 'success' : 'default'}
                  detail={result?.sourceAt ? 'Source time ' + time.format(new Date(result.sourceAt)) : checks.freshness?.path} />
                <CheckStatus label="Required fields" value={statusLabels[fields]}
                  color={fields === 'FAIL' ? 'error' : fields === 'PASS' ? 'success' : 'default'}
                  detail={checks.fields?.length ? `${checks.fields.length} configured` : ''} />
              </Stack>
              {state?.incidentId && <Alert severity="error">
                <Typography fontWeight={700}>Incident open since {time.format(new Date(state.openedAt))}</Typography>
                {issueList(result.issues)}
              </Alert>}
              {state?.lastGoodAt && <Box>
                <Typography variant="body2" fontWeight={700}>Last passing poll · {time.format(new Date(state.lastGoodAt))}</Typography>
                {values.length > 0 && (
                  <Box component="details" sx={{ mt: 0.5, '& summary': { cursor: 'pointer' } }}>
                    <summary>Last passing values</summary>
                    {values.map(([path, value]) => <Typography variant="body2" key={path} sx={{ overflowWrap: 'anywhere' }}>
                      <code>{path}</code>{' · '}{valueFormat.format(value)}
                    </Typography>)}
                  </Box>
                )}
              </Box>}
            </>
          )}
          <BusinessImpactPanel resource={resource} state={state} onSaved={onImpactSaved} />
          {!!view?.history?.length && (
            <Box>
              <Typography variant="h6" mb={1}>Incident timeline</Typography>
              <Stack component="ul" spacing={1} sx={{ listStyle: 'none', p: 0, m: 0 }}>
                {view.history.map((event) => (
                  <Box component="li" key={event.id} sx={{ borderLeft: '3px solid', borderColor: event.change === 'RECOVERED' ? 'success.main' : 'error.main', pl: 1.5, py: 0.5 }}>
                    <Typography fontWeight={700}>{changes[event.change]} · {time.format(new Date(event.observedAt))}</Typography>
                    <Typography variant="caption" color="text.secondary">
                      {event.httpStatus ? `HTTP ${event.httpStatus} · ${event.latencyMs} ms` : 'No HTTP response'}
                      {event.sourceAt && ' · Source time ' + time.format(new Date(event.sourceAt))}
                    </Typography>
                    {issueList(event.issues)}
                  </Box>
                ))}
              </Stack>
            </Box>
          )}
        </Stack>
      </CardContent>
      <Dialog open={!!draft} onClose={saving ? undefined : () => setDraft(null)} fullWidth maxWidth="sm">
        {draft && <Box component="form" onSubmit={save}>
          <DialogTitle>Edit feed checks</DialogTitle>
          <DialogContent dividers>
            {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
            <FeedCheckFields value={draft} onChange={setDraft} />
          </DialogContent>
          <DialogActions>
            <Button type="button" disabled={saving} onClick={() => setDraft(null)}>Cancel</Button>
            <Button type="submit" variant="contained" disabled={saving}>{saving ? 'Saving…' : 'Save checks'}</Button>
          </DialogActions>
        </Box>}
      </Dialog>
    </Card>
  )
}
