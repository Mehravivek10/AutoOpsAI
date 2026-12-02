import { createTheme } from '@mui/material/styles'
import palette from './palette'
import typography from './typography'

const theme = createTheme({
  palette,
  typography,
  shape: { borderRadius: 12 },
  components: {
    MuiButton: {
      defaultProps: {
        disableElevation: true,
      },
      styleOverrides: {
        root: { borderRadius: 8, paddingInline: 16, minHeight: 40 },
        containedPrimary: { boxShadow: '0 4px 12px rgba(91,91,214,.18)' },
      },
    },
    MuiCard: {
      styleOverrides: {
        root: {
          border: '1px solid #e8eaf0',
          boxShadow: '0 1px 2px rgba(23,25,39,.02), 0 8px 24px rgba(23,25,39,.035)',
        },
      },
    },
    MuiPaper: {
      styleOverrides: {
        root: { backgroundImage: 'none' },
      },
    },
    MuiTextField: {
      defaultProps: { size: 'small' },
    },
    MuiOutlinedInput: {
      styleOverrides: {
        root: { borderRadius: 8, backgroundColor: '#fff' },
      },
    },
    MuiChip: {
      styleOverrides: {
        root: { fontWeight: 700 },
      },
    },
  },
})

export default theme
