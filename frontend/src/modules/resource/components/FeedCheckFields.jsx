import { Button, MenuItem, Stack, TextField, Typography } from '@mui/material'

const types = ['NUMBER', 'STRING', 'BOOLEAN', 'OBJECT', 'ARRAY']

export default function FeedCheckFields({ value, onChange }) {
  const freshness = value.freshness
  const fields = value.fields || []

  function updateRule(index, patch) {
    onChange({ ...value, fields: fields.map((rule, i) => i === index ? { ...rule, ...patch } : rule) })
  }

  return (
    <Stack spacing={2}>
      <Typography variant="body2" color="text.secondary">
        Use JSON Pointers such as /current/time or /readings/0/value. Field rules require a value on every poll.
      </Typography>
      {freshness ? (
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} alignItems={{ sm: 'flex-start' }}>
          <TextField label="Source timestamp path" value={freshness.path} required fullWidth
            onChange={(event) => onChange({ ...value, freshness: { ...freshness, path: event.target.value } })}
            helperText="ISO-8601 with an offset or Unix seconds" />
          <TextField label="Maximum age (seconds)" type="number" value={freshness.maxAgeSeconds} required fullWidth
            inputProps={{ min: 1, max: 31536000, step: 1 }}
            onChange={(event) => onChange({
              ...value, freshness: { ...freshness, maxAgeSeconds: event.target.value === '' ? '' : Number(event.target.value) },
            })} />
          <Button type="button" onClick={() => onChange({ ...value, freshness: null })}>Remove freshness</Button>
        </Stack>
      ) : <Button type="button" sx={{ alignSelf: 'flex-start' }}
        onClick={() => onChange({ ...value, freshness: { path: '', maxAgeSeconds: 900 } })}>Add freshness check</Button>}
      {fields.map((rule, index) => (
        <Stack key={index} spacing={1.25} sx={{ p: 1.5, border: '1px solid', borderColor: 'divider', borderRadius: 1.5 }}>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
            <TextField label={`Field ${index + 1} path`} value={rule.path} fullWidth required
              onChange={(event) => updateRule(index, { path: event.target.value })} />
            <TextField select label={`Field ${index + 1} type`} value={rule.type} fullWidth
              onChange={(event) => updateRule(index, { type: event.target.value, min: null, max: null })}>
              {types.map((type) => <MenuItem key={type} value={type}>{type.toLowerCase()}</MenuItem>)}
            </TextField>
          </Stack>
          {rule.type === 'NUMBER' && (
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
              {[['min', 'minimum'], ['max', 'maximum']].map(([key, label]) => (
                <TextField key={key} label={`Field ${index + 1} ${label}`} type="number" inputProps={{ step: 'any' }}
                  value={rule[key] ?? ''} fullWidth onChange={(event) => updateRule(index, {
                    [key]: event.target.value === '' ? null : event.target.value,
                  })} />
              ))}
            </Stack>
          )}
          <Button type="button" sx={{ alignSelf: 'flex-start' }}
            onClick={() => onChange({ ...value, fields: fields.filter((_, i) => i !== index) })}>Remove field {index + 1}</Button>
        </Stack>
      ))}
      <Button type="button" disabled={fields.length >= 12} sx={{ alignSelf: 'flex-start' }}
        onClick={() => onChange({ ...value, fields: [...fields, { path: '', type: 'NUMBER' }] })}>Add field rule</Button>
    </Stack>
  )
}
