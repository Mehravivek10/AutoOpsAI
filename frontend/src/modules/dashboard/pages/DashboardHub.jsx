import React from 'react'
import Container from '@mui/material/Container'
import Typography from '@mui/material/Typography'
import Box from '@mui/material/Box'

const DashboardHub = () => {
  return (
    <Container maxWidth="xl">
      <Box py={6}>
        <Typography variant="h2">Dashboards</Typography>
        <Typography variant="body1" mt={2} color="textSecondary">
          AutoOps AI generates dashboards automatically after resource onboarding.
        </Typography>
      </Box>
    </Container>
  )
}

export default DashboardHub

