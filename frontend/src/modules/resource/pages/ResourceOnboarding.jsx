import React from 'react'
import Container from '@mui/material/Container'
import Typography from '@mui/material/Typography'
import Box from '@mui/material/Box'
import Button from '@mui/material/Button'

const ResourceOnboarding = () => {
  return (
    <Container maxWidth="md" sx={{ py: 8 }}>
      <Box>
        <Typography variant="h2">Onboard a resource</Typography>
        <Typography variant="body1" mt={2} color="text.secondary">
          Start by selecting resource type (Website, API). The platform will analyze and
          generate dashboards automatically.
        </Typography>
        <Box mt={4} display="flex" gap={2}>
          <Button variant="contained">Onboard Website</Button>
          <Button variant="outlined">Onboard API</Button>
        </Box>
      </Box>
    </Container>
  )
}

export default ResourceOnboarding
