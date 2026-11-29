import React from 'react'
import Container from '@mui/material/Container'
import Typography from '@mui/material/Typography'
import Box from '@mui/material/Box'
import Button from '@mui/material/Button'

const Login = () => {
  return (
    <Container maxWidth="sm">
      <Box py={8} display="flex" flexDirection="column" gap={2}>
        <Typography variant="h2">Sign in</Typography>
        <Button variant="contained" color="primary">Sign in with email</Button>
      </Box>
    </Container>
  )
}

export default Login

