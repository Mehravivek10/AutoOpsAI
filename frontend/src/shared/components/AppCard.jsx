import React from 'react'
import Card from '@mui/material/Card'

const AppCard = ({ children, ...props }) => {
  return (
    <Card variant="outlined" {...props}>
      {children}
    </Card>
  )
}

export default AppCard

