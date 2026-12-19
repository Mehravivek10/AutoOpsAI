import { Button } from '@mui/material'
import { Link } from 'react-router-dom'
import ROUTES from '../../routes/RouteConstants'

export default function HomeButton({ sx }) {
  return (
    <Button component={Link} to={ROUTES.HOME} color="inherit" variant="outlined" sx={sx}>
      Home
    </Button>
  )
}
