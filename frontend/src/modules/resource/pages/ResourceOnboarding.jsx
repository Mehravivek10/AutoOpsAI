import { useEffect, useState } from 'react'
import { Alert, Box, Button, Card, CardActionArea, CardContent, Chip, Container, Grid, MenuItem, Stack, TextField, Typography } from '@mui/material'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import ApiClient from '../../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'

import ThemeModeButton from '../../../shared/components/ThemeModeButton'
import HomeButton from '../../../shared/components/HomeButton'
import ROUTES from '../../../routes/RouteConstants'
import { sourcePresets } from '../sourcePresets'
import FeedCheckFields from '../components/FeedCheckFields'
import { emptyChecks } from '../feedChecks'

const ResourceOnboarding = ({ onThemeToggle }) => {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const integration = params.get('integration')
  const preset = sourcePresets.find((source) => source.id === integration)
  const [resourceName, setResourceName] = useState(preset?.name ?? '')
  const [resourceType, setResourceType] = useState(integration === 'website' ? 'WEBSITE' : 'API')
  const [resourceUrl, setResourceUrl] = useState(preset?.url ?? '')
  const [monitoringFrequency, setMonitoringFrequency] = useState(preset?.interval ?? 60)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const [limits, setLimits] = useState(null)
  const [selectedPreset, setSelectedPreset] = useState(preset?.id ?? null)
  const [feedChecks, setFeedChecks] = useState(preset?.feedChecks ?? emptyChecks)
  const [githubRepo, setGithubRepo] = useState('github/docs')
  const [latitude, setLatitude] = useState('28.6139')
  const [longitude, setLongitude] = useState('77.2090')

  useEffect(() => {
    const controller = new AbortController()
    ApiClient.get(`${API_ENDPOINTS.RESOURCES}/limits`, { signal: controller.signal })
      .then(({ data }) => {
        setLimits(data.data)
        setMonitoringFrequency((interval) => Math.max(interval, data.data.minIntervalSeconds))
      })
      .catch(() => {}) // Creation still enforces limits if the settings request fails.
    return () => controller.abort()
  }, [])

  function selectPreset(preset) {
    setResourceName(preset.name)
    setResourceType('API')
    setResourceUrl(preset.url)
    setMonitoringFrequency(Math.max(preset.interval, limits?.minIntervalSeconds ?? 10))
    setSelectedPreset(preset.id)
    setFeedChecks(preset.feedChecks ?? emptyChecks)
  }

  async function submit(event) {
    event.preventDefault()
    setError('')
    setSaving(true)
    try {
      let url = resourceUrl
      let name = resourceName
      if (selectedPreset === 'github') {
        const repository = githubRepo.trim()
        if (!/^[a-z0-9-]+\/[a-z0-9_.-]+$/i.test(repository) || repository.split('/')[1].match(/^\.{1,2}$/)) {
          setError('Enter a public GitHub repository as owner/repository.')
          return
        }
        url = 'https://api.github.com/repos/' + repository
        if (resourceName === 'GitHub Docs repository' && repository !== 'github/docs') name = repository
      }
      if (selectedPreset === 'open-meteo') {
        const lat = Number(latitude)
        const lon = Number(longitude)
        if (!latitude.trim() || !longitude.trim() || !Number.isFinite(lat) || !Number.isFinite(lon)
          || Math.abs(lat) > 90 || Math.abs(lon) > 180) {
          setError('Enter a latitude from −90 to 90 and a longitude from −180 to 180.')
          return
        }
        const weather = new URL(resourceUrl)
        weather.searchParams.set('latitude', String(lat))
        weather.searchParams.set('longitude', String(lon))
        url = weather.toString()
        if (resourceName === 'Delhi weather' && (lat !== 28.6139 || lon !== 77.2090)) {
          name = `Open-Meteo ${lat}, ${lon}`
        }
      }
      const { data } = await ApiClient.post(API_ENDPOINTS.RESOURCES, {
        resourceName: name, resourceType, resourceUrl: url, monitoringFrequency,
        feedChecks: resourceType === 'API' ? feedChecks : null,
      })
      navigate(ROUTES.MONITORS, { state: { resourceId: data.data.id } })
    } catch (err) {
      setError(err.response?.data?.error || 'Unable to onboard the resource')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 4, md: 7 } }}>
      <Stack spacing={4}>
        <Stack direction="row" alignItems="center" justifyContent="space-between" flexWrap="wrap" gap={1}>
          <Stack direction="row" spacing={1}>
            <HomeButton />
            <Button component={Link} to={ROUTES.DASHBOARD_HUB}>Dashboard</Button>
            <Button component={Link} to={ROUTES.INTEGRATIONS}>Integrations</Button>
          </Stack>
          <ThemeModeButton onClick={onThemeToggle} />
        </Stack>
        <Box>
          <Typography variant="h2" component="h1">Onboard a resource</Typography>
          <Typography variant="body1" mt={1.5} color="text.secondary" sx={{ maxWidth: 650 }}>
            Connect a public website or API and choose what to monitor.
          </Typography>
        </Box>

        <Box>
          <Typography variant="h6" mb={1.5}>Start with open data</Typography>
          <Grid container spacing={2}>
            {sourcePresets.map((preset) => (
              <Grid item xs={12} sm={6} md={3} key={preset.name}>
                <Card variant="outlined" sx={{
                  height: '100%', borderColor: selectedPreset === preset.id ? 'primary.main' : 'divider',
                  transition: 'border-color 160ms ease',
                  '&:hover, &:focus-within': { borderColor: 'primary.main' },
                }}>
                  <CardActionArea
                    aria-pressed={selectedPreset === preset.id}
                    onClick={() => selectPreset(preset)}
                    sx={{ height: '100%', alignItems: 'start', bgcolor: selectedPreset === preset.id ? 'action.selected' : 'transparent' }}
                  >
                    <CardContent sx={{ p: 2.5 }}>
                      <Typography variant="caption" color="primary.main" fontWeight={800}>{preset.source}</Typography>
                      <Typography variant="h6" mt={1}>{preset.name}</Typography>
                      <Typography variant="body2" color="text.secondary" my={1}>{preset.description}</Typography>
                      <Chip size="small" variant="outlined" label={`Every ${preset.interval / 60} min`} />
                    </CardContent>
                  </CardActionArea>
                </Card>
              </Grid>
            ))}
          </Grid>
        </Box>

        <Card component="form" onSubmit={submit} sx={{ maxWidth: 760 }}>
          <CardContent sx={{ p: { xs: 2.5, md: 3.5 } }}>
            <Stack spacing={2.5}>
              {error && <Alert severity="error">{error}</Alert>}
              <TextField label="Resource name" value={resourceName} onChange={(event) => setResourceName(event.target.value)} required />
              <TextField select label="Resource type" value={resourceType} onChange={(event) => { setResourceType(event.target.value); setSelectedPreset(null) }}>
                <MenuItem value="API">API</MenuItem>
                <MenuItem value="WEBSITE">Website</MenuItem>
              </TextField>
              {selectedPreset === 'github' && <TextField label="GitHub repository" required value={githubRepo}
                onChange={(event) => setGithubRepo(event.target.value)} helperText="Enter owner/repository for a public repository." />}
              {selectedPreset === 'open-meteo' && (
                <Stack direction={{ xs: 'column', sm: 'row' }} gap={1.5}>
                  <TextField label="Latitude" type="number" value={latitude} onChange={(event) => setLatitude(event.target.value)}
                    inputProps={{ step: 'any', min: -90, max: 90 }} required fullWidth />
                  <TextField label="Longitude" type="number" value={longitude} onChange={(event) => setLongitude(event.target.value)}
                    inputProps={{ step: 'any', min: -180, max: 180 }} required fullWidth />
                </Stack>
              )}
              {selectedPreset !== 'github' && selectedPreset !== 'open-meteo' && <TextField label="Public URL" value={resourceUrl} onChange={(event) => { setResourceUrl(event.target.value); setSelectedPreset(null) }} required helperText="Use a public http:// or https:// endpoint. Private and local network addresses are blocked." />}
              <TextField label="Monitoring interval (seconds)" type="number"
                inputProps={{ min: limits?.minIntervalSeconds ?? 10, step: 1 }}
                value={monitoringFrequency} onChange={(event) => setMonitoringFrequency(Number(event.target.value))}
                helperText={limits ? `Minimum ${limits.minIntervalSeconds} seconds` : undefined} required />
              {resourceType === 'API' && (
                <Box>
                  <Typography variant="h6" mb={1}>Feed checks</Typography>
                  <FeedCheckFields value={feedChecks} onChange={setFeedChecks} />
                </Box>
              )}
              {limits && <Typography variant="caption" color="text.secondary">
                Up to {limits.maxActive} active monitors and {limits.maxResources} saved resources per account.
              </Typography>}
              <Stack direction="row" spacing={1} justifyContent="flex-end">
                <Button component={Link} to={ROUTES.DASHBOARD_HUB} color="inherit">Cancel</Button>
                <Button type="submit" variant="contained" disabled={saving}>{saving ? 'Connecting...' : 'Connect resource'}</Button>
              </Stack>
            </Stack>
          </CardContent>
        </Card>
      </Stack>
    </Container>
  )
}

export default ResourceOnboarding
