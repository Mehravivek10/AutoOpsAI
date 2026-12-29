import Reliability from './Reliability'
import ServiceCatalog from './ServiceCatalog'
import { useEffect, useState } from 'react'
import {
  Alert, Box, Button, Card, CardContent, Chip, MenuItem, Stack,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography,
} from '@mui/material'
import { Link } from 'react-router-dom'
import { ProductLogo } from '../observability/ui'
import TimeRangeHistory from '../dashboard/components/TimeRangeHistory'
import ApiClient from '../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'
import ROUTES from '../../routes/RouteConstants'

const endpoint = '/api/v1/organizations'
const roleName = { OWNER: 'Owner', ADMIN: 'Administrator', ENGINEER: 'Engineer', VIEWER: 'Viewer' }
const formatTime = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })
const canManage = (role, target) => target !== 'OWNER' && (role === 'OWNER' || role === 'ADMIN' && target !== 'ADMIN')

function MemberList({ workspace, mutate, pending }) {
  const { role, personal } = workspace.organization
  const [username, setUsername] = useState('')
  const [newRole, setNewRole] = useState('VIEWER')
  const roles = ['ADMIN', 'ENGINEER', 'VIEWER'].filter((target) => canManage(role, target))

  async function add(event) {
    event.preventDefault()
    if (await mutate((url) => ApiClient.post(url + '/members', { username: username.trim(), role: newRole }))) {
      setUsername('')
    }
  }

  return (
    <Card variant="outlined">
      <CardContent>
        <Stack spacing={2}>
          <Typography variant="h3">Members</Typography>
          {!personal && roles.length > 0 && (
            <Stack component="form" onSubmit={add} direction={{ xs: 'column', sm: 'row' }} gap={1}>
              <TextField label="Existing username" value={username} required inputProps={{ maxLength: 150 }}
                onChange={(event) => setUsername(event.target.value)} />
              <TextField select label="Member role" value={newRole} sx={{ minWidth: 144 }}
                onChange={(event) => setNewRole(event.target.value)}>
                {roles.map((target) => <MenuItem key={target} value={target}>{roleName[target]}</MenuItem>)}
              </TextField>
              <Button type="submit" variant="contained" disabled={pending || !username.trim()}>Add member</Button>
            </Stack>
          )}
          <TableContainer>
            <Table size="small" aria-label="Organization members">
              <TableHead><TableRow><TableCell>Username</TableCell><TableCell>Role</TableCell><TableCell /></TableRow></TableHead>
              <TableBody>
                {workspace.members.map((member) => {
                  const editable = !personal && canManage(role, member.role)
                  return (
                    <TableRow key={member.id}>
                      <TableCell component="th" scope="row">{member.username}</TableCell>
                      <TableCell>
                        {editable ? (
                          <TextField select value={member.role} disabled={pending} sx={{ minWidth: 140 }}
                            SelectProps={{ inputProps: { 'aria-label': `Role for ${member.username}` } }}
                            onChange={(event) => {
                              const nextRole = event.target.value
                              void mutate((url) => ApiClient.patch(url + '/members/' + member.id, { role: nextRole }))
                            }}>
                            {roles.map((target) => <MenuItem key={target} value={target}>{roleName[target]}</MenuItem>)}
                          </TextField>
                        ) : roleName[member.role]}
                      </TableCell>
                      <TableCell align="right">
                        {editable && <Button color="error" disabled={pending}
                          aria-label={`Remove ${member.username}`}
                          onClick={() => mutate((url) => ApiClient.delete(url + '/members/' + member.id))}>Remove</Button>}
                      </TableCell>
                    </TableRow>
                  )
                })}
              </TableBody>
            </Table>
          </TableContainer>
        </Stack>
      </CardContent>
    </Card>
  )
}

function MonitorList({ workspace, mutate, pending }) {
  const { id, personal, role } = workspace.organization
  const [candidate, setCandidate] = useState('')
  const [candidates, setCandidates] = useState(null)
  const [history, setHistory] = useState(null)
  const [listError, setListError] = useState('')
  const canShare = !personal && role !== 'VIEWER'

  useEffect(() => {
    if (!canShare) return
    const controller = new AbortController()
    ApiClient.get(API_ENDPOINTS.RESOURCES, { params: { page: 0, size: 100 }, signal: controller.signal })
      .then(({ data }) => { if (!controller.signal.aborted) setCandidates(data.data.content) })
      .catch(() => { if (!controller.signal.aborted) setListError('Could not load your monitors.') })
    return () => controller.abort()
  }, [canShare])

  const visibleHistory = workspace.monitors.find((monitor) => monitor.id === history)
  const unshared = candidates?.filter((resource) => !workspace.monitors.some((monitor) => monitor.id === resource.id))

  return (
    <Stack spacing={2}>
      <Card variant="outlined">
        <CardContent>
          <Stack spacing={2}>
            <Typography variant="h3">{personal ? 'Personal monitors' : 'Shared monitors'}</Typography>
            {canShare && <Typography variant="body2" color="text.secondary">
              Share an existing personal monitor’s availability history with this organization.
            </Typography>}
            {canShare && listError && <Alert severity="warning">{listError}</Alert>}
            {canShare && unshared?.length > 0 && (
              <Stack component="form" direction={{ xs: 'column', sm: 'row' }} gap={1} onSubmit={async (event) => {
                event.preventDefault()
                if (await mutate((url) => ApiClient.put(url + '/monitors/' + candidate))) setCandidate('')
              }}>
                <TextField select label="Monitor to share" required value={unshared.some((resource) => resource.id === candidate) ? candidate : ''}
                  sx={{ minWidth: 210 }} onChange={(event) => setCandidate(event.target.value)}>
                  {unshared.map((resource) => <MenuItem key={resource.id} value={resource.id}>{resource.resourceName}</MenuItem>)}
                </TextField>
                <Button type="submit" variant="contained" disabled={pending || !candidate}>Share monitor</Button>
              </Stack>
            )}
            {canShare && candidates?.length === 0 && (
              <Button component={Link} to={ROUTES.RESOURCE_ONBOARD} sx={{ alignSelf: 'flex-start' }}>Create a monitor</Button>
            )}
            {workspace.monitors.length === 0 ? (
              <Typography color="text.secondary" variant="body2">
                {personal ? 'Create a monitor to start collecting checks.' : 'This organization has no shared monitors.'}
              </Typography>
            ) : (
              <TableContainer>
                <Table size="small" aria-label="Organization monitors">
                  <TableHead><TableRow><TableCell>Monitor</TableCell><TableCell>Last check</TableCell><TableCell align="right">Availability</TableCell><TableCell /></TableRow></TableHead>
                  <TableBody>
                    {workspace.monitors.map((monitor) => (
                      <TableRow key={monitor.id}>
                        <TableCell component="th" scope="row">
                          <Button onClick={() => setHistory(monitor.id)} aria-pressed={history === monitor.id}>{monitor.name}</Button>
                        </TableCell>
                        <TableCell>{monitor.checked ? formatTime.format(new Date(monitor.checked)) : 'Unknown'}</TableCell>
                        <TableCell align="right">{monitor.availability != null ? monitor.availability + '%' : 'Unknown'}</TableCell>
                        <TableCell align="right">
                          {canShare && (monitor.owned || role !== 'ENGINEER') && (
                            <Button color="error" disabled={pending} aria-label={`Unshare ${monitor.name}`}
                              onClick={() => mutate((url) => ApiClient.delete(url + '/monitors/' + monitor.id))}>Unshare</Button>
                          )}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </TableContainer>
            )}
          </Stack>
        </CardContent>
      </Card>
      {visibleHistory && <section aria-label={visibleHistory.name + ' availability'}>
        <Typography component="h3" variant="h6" mb={1}>{visibleHistory.name} availability</Typography>
        <TimeRangeHistory key={visibleHistory.id} url={`${endpoint}/${id}/monitors/${visibleHistory.id}/history`} unit="%" />
      </section>}
    </Stack>
  )
}

function Workspace({ workspace, mutate, pending }) {
  const [name, setName] = useState(workspace.organization.name)
  const { organization } = workspace
  return (
    <Stack spacing={2}>
      <Stack direction="row" alignItems="center" gap={1.5}>
        <Typography variant="h2">{organization.name}</Typography>
        <Chip label={roleName[organization.role]} size="small" />
      </Stack>
      {!organization.personal && canManage(organization.role, 'ENGINEER') && (
        <Stack component="form" direction={{ xs: 'column', sm: 'row' }} gap={1}
          onSubmit={(event) => { event.preventDefault(); void mutate((url) => ApiClient.patch(url, { name: name.trim() })) }}>
          <TextField label="Organization name" value={name} onChange={(event) => setName(event.target.value)}
            required inputProps={{ maxLength: 100 }} />
          <Button type="submit" disabled={pending || !name.trim() || name.trim() === organization.name}>Rename</Button>
        </Stack>
      )}
      <Reliability workspace={workspace} />
      <ServiceCatalog workspace={workspace} mutate={mutate} pending={pending} />
      <MemberList workspace={workspace} mutate={mutate} pending={pending} />
      <MonitorList workspace={workspace} mutate={mutate} pending={pending} />
    </Stack>
  )
}

export default function Organizations() {
  const [organizations, setOrganizations] = useState([])
  const [selectedId, setSelectedId] = useState('')
  const [snapshot, setSnapshot] = useState(null)
  const [name, setName] = useState('')
  const [revision, setRevision] = useState(0)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  const workspace = snapshot?.id === selectedId ? snapshot.data : null

  useEffect(() => {
    const controller = new AbortController()
    ApiClient.get(endpoint, { signal: controller.signal }).then(({ data }) => {
      if (controller.signal.aborted) return
      setOrganizations(data.data)
      setSelectedId((current) => data.data.some(({ id }) => id === current) ? current : (data.data[0]?.id ?? ''))
    }).catch(() => { if (!controller.signal.aborted) setError('Could not load organizations.') })
    return () => controller.abort()
  }, [revision])

  useEffect(() => {
    if (!selectedId) return
    const controller = new AbortController()
    const load = () => ApiClient.get(endpoint + '/' + selectedId, { signal: controller.signal }).then(({ data }) => {
      if (!controller.signal.aborted) setSnapshot({ id: selectedId, data: data.data })
    }).catch(() => {
      if (!controller.signal.aborted) {
        setSnapshot(null)
        setError('Could not load this organization.')
      }
    })
    void load()
    const timer = setInterval(load, 30000)
    return () => { clearInterval(timer); controller.abort() }
  }, [selectedId, revision])

  async function mutate(action) {
    setError('')
    setPending(true)
    try {
      await action(endpoint + '/' + selectedId)
      setRevision((previous) => previous + 1)
      return true
    } catch (problem) {
      setError(problem.response?.data?.message || problem.response?.data?.error || 'Could not save the change.')
      return false
    } finally {
      setPending(false)
    }
  }

  async function create(event) {
    event.preventDefault()
    await mutate(async () => {
      const { data } = await ApiClient.post(endpoint, { name: name.trim() })
      setOrganizations((current) => [...current, data.data])
      setSelectedId(data.data.id)
      setName('')
    })
  }

  return (
    <Box className="ops-ui" minHeight="100vh">
      <Box component="header" sx={{ bgcolor: 'background.paper', borderBottom: '1px solid', borderColor: 'divider' }}>
        <Stack direction="row" alignItems="center" justifyContent="space-between" maxWidth={1160} mx="auto" px={2} py={2}>
          <ProductLogo />
          <Button component={Link} to={ROUTES.DASHBOARD_HUB}>Dashboard</Button>
        </Stack>
      </Box>
      <Stack component="main" maxWidth={1160} mx="auto" px={2} py={4} spacing={3}>
        <Typography component="h1" variant="h2">Organizations</Typography>
        {error && <Alert severity="error">{error}</Alert>}
        <Stack direction={{ xs: 'column', md: 'row' }} justifyContent="space-between" gap={2}>
          <TextField select label="Organization" value={selectedId} disabled={pending || organizations.length === 0}
            sx={{ minWidth: 240 }} onChange={(event) => { setError(''); setSelectedId(event.target.value) }}>
            {organizations.map((organization) => <MenuItem key={organization.id} value={organization.id}>{organization.name}</MenuItem>)}
          </TextField>
          <Stack component="form" onSubmit={create} direction={{ xs: 'column', sm: 'row' }} gap={1}>
            <TextField label="New organization name" value={name} onChange={(event) => setName(event.target.value)}
              required inputProps={{ maxLength: 100 }} />
            <Button variant="contained" type="submit" disabled={pending || !name.trim()}>Create organization</Button>
          </Stack>
        </Stack>
        {workspace ? <Workspace key={workspace.organization.id} workspace={workspace} mutate={mutate} pending={pending} />
          : !error && <Typography role="status" color="text.secondary">Loading workspace…</Typography>}
      </Stack>
    </Box>
  )
}
