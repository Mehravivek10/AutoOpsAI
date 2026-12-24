import { Button } from '@mui/material'
import { useTheme } from '@mui/material/styles'

export default function ThemeModeButton({ onClick }) {
  const { palette } = useTheme()

  return (
    <Button color="inherit" variant="outlined" onClick={onClick}>
      {palette.mode === 'dark' ? 'Light mode' : 'Black theme'}
    </Button>
  )
}
