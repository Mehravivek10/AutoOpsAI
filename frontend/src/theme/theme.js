import { createTheme } from '@mui/material/styles'
import palette from './palette'
import typography from './typography'

const theme = createTheme({
  palette,
  typography,
  components: {
    MuiButton: {
      defaultProps: {
        disableElevation: true,
      },
    },
  },
})

export default theme

