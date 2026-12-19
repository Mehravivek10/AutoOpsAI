import { Button, Container, Stack, Typography, Box, Card, CardContent, Grid, AppBar, Toolbar, Chip } from '@mui/material'
import { Link as RouterLink } from 'react-router-dom'
import ROUTES from '../routes/RouteConstants'
import { useAuthStore } from '../store/authStore'

const features = [
  { title: 'Resource onboarding', text: 'Register websites and APIs in a few steps.', mark: '01' },
  { title: 'Live monitoring', text: 'Track availability, latency and API response data.', mark: '02' },
  { title: 'Automatic dashboards', text: 'Generate operational widgets from each resource.', mark: '03' },
]

const Landing = () => {
  const signedIn = useAuthStore((state) => Boolean(state.session))
  const primaryRoute = signedIn ? ROUTES.DASHBOARD_HUB : ROUTES.LOGIN

  return (
    <Box sx={{ minHeight: '100vh', bgcolor: '#f9fafc', overflow: 'hidden' }}>
      <AppBar position="static" color="transparent" elevation={0} sx={{ borderBottom: '1px solid', borderColor: 'divider', bgcolor: 'rgba(255,255,255,.82)' }}>
        <Toolbar sx={{ justifyContent: 'space-between', maxWidth: 1180, width: '100%', mx: 'auto', minHeight: 72 }}>
          <Stack direction="row" alignItems="center" spacing={1.2}>
            <Box sx={{ width: 30, height: 30, borderRadius: 2, bgcolor: 'primary.main', display: 'grid', placeItems: 'center', color: '#fff', fontSize: 14, fontWeight: 800 }}>A</Box>
            <Typography variant="h6" fontWeight={800} color="text.primary">AutoOps AI</Typography>
          </Stack>
          <Stack direction="row" spacing={1}>
            <Button component={RouterLink} to={primaryRoute} variant="contained">{signedIn ? 'Dashboard' : 'Sign in'}</Button>
          </Stack>
        </Toolbar>
      </AppBar>

      <Container maxWidth="lg" sx={{ position: 'relative' }}>
        <Box sx={{ position: 'absolute', width: 420, height: 420, borderRadius: '50%', bgcolor: 'rgba(91,91,214,.06)', filter: 'blur(20px)', right: -260, top: 40 }} />
        <Stack alignItems="center" textAlign="center" spacing={3} sx={{ py: { xs: 8, md: 11 }, position: 'relative' }}>
          <Chip label="AI-powered operations" size="small" sx={{ bgcolor: '#eeeeff', color: 'primary.main', border: '1px solid #dcddff', height: 32, px: 1 }} />
          <Typography variant="h1" sx={{ maxWidth: 900, fontSize: { xs: '2.75rem', md: '4.35rem' } }}>
            Monitor resources. <Box component="span" sx={{ color: 'primary.main' }}>Act with clarity.</Box>
          </Typography>
          <Typography variant="h6" color="text.secondary" sx={{ maxWidth: 650, fontWeight: 400, lineHeight: 1.75 }}>
            Onboard websites and APIs, collect live metrics, and give your team one intelligent operational view.
          </Typography>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
            <Button component={RouterLink} to={primaryRoute} variant="contained" size="large">{signedIn ? 'Open dashboard' : 'Start for free'}</Button>
            <Button component={RouterLink} to={ROUTES.RESOURCE_ONBOARD} variant="outlined" size="large">Onboard resource</Button>
          </Stack>
        </Stack>

        <Grid container spacing={3} sx={{ pb: 8 }}>
          {features.map((feature) => (
            <Grid item xs={12} md={4} key={feature.title}>
              <Card variant="outlined" sx={{ height: '100%', borderRadius: 3, transition: 'transform .2s, box-shadow .2s', '&:hover': { transform: 'translateY(-4px)', boxShadow: '0 18px 36px rgba(23,25,39,.08)' } }}>
                <CardContent sx={{ p: 3.5 }}>
                  <Typography sx={{ color: 'primary.main', fontSize: 12, fontWeight: 800, letterSpacing: 1.2, mb: 2 }}>{feature.mark}</Typography>
                  <Typography variant="h6" gutterBottom>{feature.title}</Typography>
                  <Typography color="text.secondary">{feature.text}</Typography>
                </CardContent>
              </Card>
            </Grid>
          ))}
        </Grid>
      </Container>
    </Box>
  )
}

export default Landing
