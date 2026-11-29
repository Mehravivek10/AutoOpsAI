import React from 'react'
import Button from '@mui/material/Button'

const AppButton = ({ children, ...props }) => {
  return (
    <Button {...props}>
      {children}
    </Button>
  )
}

export default AppButton

