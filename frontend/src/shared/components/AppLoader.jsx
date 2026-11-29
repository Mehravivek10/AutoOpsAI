import React from 'react'
import CircularProgress from '@mui/material/CircularProgress'
import Box from '@mui/material/Box'

const AppLoader = () => (
  <Box display="flex" alignItems="center" justifyContent="center" minHeight="40vh">
    <CircularProgress />
  </Box>
)

export default AppLoader

