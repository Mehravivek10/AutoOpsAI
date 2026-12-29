import { useState } from 'react'
import {
  Button, Card, CardContent, Chip, Dialog, DialogActions, DialogContent, DialogTitle,
  MenuItem, Stack, TextField, Typography,
} from '@mui/material'
import ApiClient from '../../services/api/ApiClient'
import TimeRangeHistory from '../dashboard/components/TimeRangeHistory'

const types = {
  REST_API: 'REST API', WEB_APPLICATION: 'Web application', MICROSERVICE: 'Microservice',
  GRAPHQL_API: 'GraphQL API', DATABASE: 'Database', MESSAGE_BROKER: 'Message broker',
  BACKGROUND_WORKER: 'Background worker', SCHEDULED_JOB: 'Scheduled job',
  THIRD_PARTY_API: 'Third-party API', EXTERNAL_DEPENDENCY: 'External dependency',
}
const row = { xs: 'column', sm: 'row' }
const selected = (items, id) => items.find((item) => item.id === id) ?? items[0]

function Picker({ label, items, value, onChange }) {
  return (
    <TextField select label={label} fullWidth disabled={!items.length} value={value?.id ?? ''}
      onChange={(event) => onChange(event.target.value)}>
      {items.length ? items.map((item) => <MenuItem key={item.id} value={item.id}>{item.name}</MenuItem>)
        : <MenuItem value="">None</MenuItem>}
    </TextField>
  )
}

function CreateDialog({ kind, pending, close, save }) {
  const [error, setError] = useState('')
  async function submit(event) {
    event.preventDefault()
    const values = Object.fromEntries(new FormData(event.currentTarget))
    if (kind === 'monitor') values.interval = Number(values.interval)
    if (await save(values)) close()
    else setError('Could not save. Check the name, permissions and field values.')
  }
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={pending ? undefined : close}>
      <form onSubmit={submit}>
        <DialogTitle>New {kind}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} pt={1}>
            <TextField required autoFocus label="Name" name="name" inputProps={{ maxLength: 100 }} />
            {kind === 'service' && <>
              <TextField select label="Service type" name="type" defaultValue="REST_API">
                {Object.entries(types).map(([id, label]) => <MenuItem key={id} value={id}>{label}</MenuItem>)}
              </TextField>
              <TextField required label="Owning team" name="team" inputProps={{ maxLength: 100 }} />
              <TextField select label="Criticality" name="criticality" defaultValue="MEDIUM">
                {['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((level) => <MenuItem key={level} value={level}>{level}</MenuItem>)}
              </TextField>
              <TextField label="Description" name="description" multiline inputProps={{ maxLength: 1000 }} />
              <TextField label="Tags" name="tags" inputProps={{ maxLength: 250 }} />
              <TextField label="Runbook URL" name="runbook" type="url" inputProps={{ maxLength: 500, pattern: 'https://.*' }} />
            </>}
            {kind === 'monitor' && <>
              <TextField select label="HTTP check" name="type" defaultValue="API">
                <MenuItem value="API">API · GET</MenuItem><MenuItem value="WEBSITE">Website · HEAD</MenuItem>
              </TextField>
              <TextField required label="Endpoint URL" type="url" name="url" inputProps={{ maxLength: 2048 }}
                helperText="Visible to organization editors. Keep credentials out of URLs." />
              <TextField label="Bearer token (optional)" type="password" name="bearerToken" autoComplete="new-password"
                helperText="HTTPS only. Stored encrypted when the server has a monitoring key." />
              <TextField required label="Interval in seconds" type="number" name="interval" defaultValue={60}
                inputProps={{ min: 10, max: 86400 }} />
              <Typography variant="body2">Uses the organization owner’s monitoring quota. This check stays with the organization if you leave.</Typography>
            </>}
            {error && <Typography color="error" role="alert">{error}</Typography>}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button disabled={pending} onClick={close}>Cancel</Button>
          <Button disabled={pending} type="submit" variant="contained">Create {kind}</Button>
        </DialogActions>
      </form>
    </Dialog>
  )
}

function MonitorDetails({ monitor, org, edit, pending, mutate }) {
  const [latency, setLatency] = useState(false)
  const active = monitor.status === 'ACTIVE'
  const path = '/monitors/' + monitor.id
  return (
    <>
      <Stack direction={row} gap={1} alignItems={{ sm: 'center' }} flexWrap="wrap">
        <Chip size="small" label={active ? 'Active' : 'Paused'} />
        <Typography variant="body2" sx={{ overflowWrap: 'anywhere' }}>
          {monitor.type} · Every {monitor.interval}s {monitor.url && '· ' + monitor.url}
        </Typography>
        {edit && <Button disabled={pending} onClick={() => mutate((url) => ApiClient.patch(url + path, { active: !active }))}>
          {active ? 'Pause' : 'Resume'}
        </Button>}
      </Stack>
      <Typography variant="body2" color="text.secondary">
        {monitor.checked ? 'Last check · ' + new Date(monitor.checked).toLocaleString() + ' · ' +
          (monitor.availability === 100 ? 'Up' : 'Down') : 'Awaiting first check'}
      </Typography>
      <Stack direction="row" gap={1}>
        <Button variant={!latency ? 'contained' : 'outlined'} onClick={() => setLatency(false)}>Availability</Button>
        <Button variant={latency ? 'contained' : 'outlined'} onClick={() => setLatency(true)}>Response time</Button>
      </Stack>
      <TimeRangeHistory url={'/api/v1/organizations/' + org + path + (latency ? '/latency' : '/history')}
        unit={latency ? 'ms' : '%'} autoRefresh={active} />
    </>
  )
}

export default function ServiceCatalog({ workspace, mutate, pending }) {
  const { catalog, organization } = workspace
  const manage = ['OWNER', 'ADMIN'].includes(organization.role)
  const edit = organization.role !== 'VIEWER'
  const [ids, setIds] = useState({})
  const [dialog, setDialog] = useState('')
  const project = selected(catalog.projects, ids.project)
  const environments = catalog.environments.filter((item) => item.projectId === project?.id)
  const environment = selected(environments, ids.environment)
  const services = catalog.services.filter((item) => item.environmentId === environment?.id)
  const service = selected(services, ids.service)
  const monitors = catalog.monitors.filter((item) => item.serviceId === service?.id)
  const monitor = selected(monitors, ids.monitor)
  const paths = {
    project: '/projects', environment: '/projects/' + project?.id + '/environments',
    service: '/environments/' + environment?.id + '/services', monitor: '/services/' + service?.id + '/monitors',
  }
  function select(kind, id) {
    setIds((current) => ({ ...current, [kind]: id }))
  }
  function save(body) {
    return mutate(async (url) => {
      const result = await ApiClient.post(url + paths[dialog], body)
      select(dialog, result.data.data)
    })
  }
  return (
    <Card variant="outlined">
      <CardContent>
        <Stack spacing={2}>
          <Typography variant="h3">Service catalog</Typography>
          <Typography variant="body2" color="text.secondary">
            {project ? 'Explore organization-owned services and their HTTP checks.' :
              manage ? 'Create a project, then add an environment and a service to start monitoring.' : 'No projects yet.'}
          </Typography>
          <Stack direction={row} gap={1.5}>
            <Picker label="Project" items={catalog.projects} value={project} onChange={(id) => select('project', id)} />
            <Picker label="Environment" items={environments} value={environment} onChange={(id) => select('environment', id)} />
            <Picker label="Service" items={services} value={service} onChange={(id) => select('service', id)} />
          </Stack>
          {edit && <Stack direction="row" gap={1} flexWrap="wrap">
            {manage && <Button onClick={() => setDialog('project')}>+ Project</Button>}
            {manage && project && <Button onClick={() => setDialog('environment')}>+ Environment</Button>}
            {environment && <Button onClick={() => setDialog('service')}>+ Service</Button>}
            {service && <Button variant="contained" onClick={() => setDialog('monitor')}>+ Monitor</Button>}
          </Stack>}
          {service && <>
            <Stack direction="row" gap={1} alignItems="center" flexWrap="wrap">
              <Typography variant="h6">{service.name}</Typography>
              <Chip size="small" label={types[service.type]} />
              <Chip size="small" label={service.criticality} />
              <Typography variant="body2">{service.team}</Typography>
              {service.runbook && <Button href={service.runbook} target="_blank" rel="noopener noreferrer">Runbook ↗</Button>}
            </Stack>
            {service.description && <Typography sx={{ overflowWrap: 'anywhere' }}>{service.description}</Typography>}
            {service.tags && <Typography variant="body2" color="text.secondary">{service.tags}</Typography>}
            {monitor ? <>
              <Picker label="Organization monitor" items={monitors} value={monitor} onChange={(id) => select('monitor', id)} />
              <MonitorDetails key={monitor.id} monitor={monitor} org={organization.id} edit={edit} pending={pending} mutate={mutate} />
            </> : <Typography variant="body2">No HTTP checks configured for this service.</Typography>}
          </>}
        </Stack>
      </CardContent>
      {dialog && <CreateDialog kind={dialog} pending={pending} close={() => setDialog('')} save={save} />}
    </Card>
  )
}
