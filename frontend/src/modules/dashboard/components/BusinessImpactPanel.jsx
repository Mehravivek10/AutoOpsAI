import { useState } from 'react'
import {
  Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle,
  MenuItem, Stack, TextField, Typography,
} from '@mui/material'
import ApiClient from '../../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'
import { monoFamily } from '../../../theme/typography'

const currencies = ['USD', 'EUR', 'GBP', 'INR']
const numberFormat = new Intl.NumberFormat(undefined, { maximumFractionDigits: 2 })
const limits = { min: 0.01, max: 1000000, step: 0.01 }

export default function BusinessImpactPanel({ resource, state, onSaved }) {
  const impact = resource.businessImpact
  const [draft, setDraft] = useState(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const showExposure = impact && resource.status === 'ACTIVE' && state?.incidentId
  const value = impact?.currency && new Intl.NumberFormat(undefined, {
    style: 'currency',
    currency: impact.currency,
    maximumFractionDigits: 4,
  }).format(impact.operationsPerMinute * impact.valuePerOperation)

  function edit() {
    setError('')
    setDraft({
      workflow: impact?.workflow ?? '',
      operationsPerMinute: impact?.operationsPerMinute ?? '',
      currency: impact?.currency ?? '',
      valuePerOperation: impact?.valuePerOperation ?? '',
    })
  }

  function change(field) {
    return (event) => setDraft((current) => ({ ...current, [field]: event.target.value }))
  }

  async function save(businessImpact) {
    setSaving(true)
    setError('')
    try {
      const { data } = await ApiClient.put(`${API_ENDPOINTS.RESOURCES}/${resource.id}`, { businessImpact })
      onSaved(data.data)
      setDraft(null)
    } catch (err) {
      setError(err.response?.data?.error || 'Unable to save business impact. Try again.')
    } finally {
      setSaving(false)
    }
  }

  function submit(event) {
    event.preventDefault()
    void save({
      workflow: draft.workflow.trim(),
      operationsPerMinute: Number(draft.operationsPerMinute),
      currency: draft.currency || null,
      valuePerOperation: draft.currency ? Number(draft.valuePerOperation) : null,
    })
  }

  return (
    <Box component="section" aria-label="Business impact"
      sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 1.5, p: 1.5 }}>
      <Stack direction="row" gap={1} alignItems="center" justifyContent="space-between" flexWrap="wrap">
        <Typography component="h3" variant="h6">Business impact</Typography>
        <Button size="small" variant="outlined" onClick={edit}>{impact ? 'Edit impact' : 'Configure impact'}</Button>
      </Stack>
      <Typography variant="body2" color="text.secondary" sx={{ overflowWrap: 'anywhere' }}>
        {impact ? impact.workflow : 'Link this feed to a workflow and enter its typical volume.'}
      </Typography>
      {showExposure && (
        <Box sx={{ mt: 1 }}>
          <Typography fontWeight={700} sx={{ fontFamily: monoFamily, fontVariantNumeric: 'tabular-nums' }}>
            {numberFormat.format(impact.operationsPerMinute)} operations/min potentially exposed{value && ` · ${value}/min`}
          </Typography>
          <Typography variant="caption" color="text.secondary">
            Estimate from the configured typical volume{value ? ' × value per operation' : ''}, assuming all operations
            depend on this feed. Actual failures and revenue loss are unmeasured.
          </Typography>
        </Box>
      )}
      {impact && !showExposure && (
        <Typography variant="caption" color="text.secondary" display="block" mt={1}>
          Exposure appears here when active monitoring reports an open incident.
        </Typography>
      )}
      <Dialog open={!!draft} onClose={saving ? undefined : () => setDraft(null)} fullWidth maxWidth="sm">
        {draft && (
          <Box component="form" onSubmit={submit}>
            <DialogTitle>Configure business impact</DialogTitle>
            <DialogContent dividers>
              <Stack spacing={2}>
                {error && <Alert severity="error">{error}</Alert>}
                <TextField required label="Business workflow" placeholder="e.g. Checkout inventory"
                  value={draft.workflow} onChange={change('workflow')} inputProps={{ maxLength: 100 }} />
                <TextField required type="number" label="Typical operations per minute"
                  value={draft.operationsPerMinute} onChange={change('operationsPerMinute')} inputProps={limits} />
                <TextField select label="Currency" value={draft.currency} onChange={change('currency')}>
                  <MenuItem value="">Volume only</MenuItem>
                  {currencies.map((currency) => <MenuItem key={currency} value={currency}>{currency}</MenuItem>)}
                </TextField>
                {draft.currency && <TextField required type="number" label="Value per operation"
                  value={draft.valuePerOperation} onChange={change('valuePerOperation')} inputProps={limits} />}
              </Stack>
            </DialogContent>
            <DialogActions sx={{ flexWrap: 'wrap' }}>
              {impact && <Button type="button" disabled={saving} onClick={() => void save({})}>Remove impact</Button>}
              <Button type="button" disabled={saving} onClick={() => setDraft(null)}>Cancel</Button>
              <Button type="submit" variant="contained" disabled={saving}>{saving ? 'Saving…' : 'Save impact'}</Button>
            </DialogActions>
          </Box>
        )}
      </Dialog>
    </Box>
  )
}
