import React from 'react'
import { Button, Container, Stack, Typography, Box, Card, CardContent, Grid, AppBar, Toolbar } from '@mui/material'
import { Link as RouterLink } from 'react-router-dom'
import ROUTES from '../routes/RouteConstants'

const features = [
  { title: 'Resource onboarding', text: 'Register websites and APIs in a few steps.' },
  { title: 'Live monitoring', text: 'Track availability, latency and API response data.' },
  { title: 'Automatic dashboards', text: 'Generate operational widgets from each resource.' },
]

const Landing = () => (
  <Box sx={{ minHeight: '100vh', bgcolor: 'background.default' }}>
    <AppBar position="static" color="transparent" elevation={0} sx={{ borderBottom: '1px solid', borderColor: 'divider' }}>
      <Toolbar sx={{ justifyContent: 'space-between', maxWidth: 1120, width: '100%', mx: 'auto' }}>
        <Typography variant="h6" fontWeight={800} color="primary">AutoOps AI</Typography>
        <Stack direction="row" spacing={1}>
          <Button component={RouterLink} to={ROUTES.LOGIN}>Sign in</Button>
          <Button component={RouterLink} to={ROUTES.LOGIN} variant="contained">Get started</Button>
        </Stack>
      </Toolbar>
    </AppBar>

    <Container maxWidth="lg">
      <Stack alignItems="center" textAlign="center" spacing={3} sx={{ py: { xs: 8, md: 12 } }}>
        <Typography variant="overline" color="primary.main" sx={{ letterSpacing: 2 }}>Cloud operations, simplified</Typography>
        <Typography variant="h1" sx={{ maxWidth: 850, fontSize: { xs: '2.5rem', md: '4rem' }, lineHeight: 1.08 }}>
          Monitor resources and generate dashboards automatically
        </Typography>
        <Typography variant="h6" color="text.secondary" sx={{ maxWidth: 650, fontWeight: 400 }}>
          Onboard websites and APIs, collect live metrics, and give your team an operational view in one place.
        </Typography>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
          <Button component={RouterLink} to={ROUTES.LOGIN} variant="contained" size="large">Start for free</Button>
          <Button component={RouterLink} to={ROUTES.RESOURCE_ONBOARD} variant="outlined" size="large">Onboard resource</Button>
        </Stack>
      </Stack>

      <Grid container spacing={3} sx={{ pb: 8 }}>
        {features.map((feature) => (
          <Grid item xs={12} md={4} key={feature.title}>
            <Card variant="outlined" sx={{ height: '100%', borderRadius: 3 }}>
              <CardContent sx={{ p: 3 }}>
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

export default Landing