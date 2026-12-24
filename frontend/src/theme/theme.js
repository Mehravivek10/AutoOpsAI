import { alpha, createTheme } from '@mui/material/styles'
import { blackPalette, lightPalette } from './palette'
import typography from './typography'

function makeTheme(palette) {
  return createTheme({
    palette,
    typography,
    shape: { borderRadius: 14 },
    components: {
      MuiCssBaseline: {
        styleOverrides: {
          '::selection': { color: palette.primary.contrastText, backgroundColor: palette.primary.main },
          '@media (prefers-reduced-motion: reduce)': {
            '*, *::before, *::after': {
              animationDuration: '0.01ms !important',
              transitionDuration: '0.01ms !important',
              scrollBehavior: 'auto !important',
            },
          },
        },
      },
      MuiButtonBase: {
        styleOverrides: {
          root: {
            '&.Mui-focusVisible': {
              outline: `2px solid ${palette.primary.main}`,
              outlineOffset: 2,
            },
          },
        },
      },
      MuiButton: {
        defaultProps: { disableElevation: true },
        styleOverrides: {
          root: { borderRadius: 9, paddingInline: 16, minHeight: 40 },
          outlinedInherit: { borderColor: palette.divider },
        },
      },
      MuiCard: {
        styleOverrides: {
          root: { border: `1px solid ${palette.divider}` },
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
          root: {
            borderRadius: 9,
            backgroundColor: alpha(palette.text.primary, 0.025),
            '& .MuiOutlinedInput-notchedOutline': { borderColor: palette.divider },
          },
        },
      },
      MuiChip: {
        styleOverrides: {
          root: { fontWeight: 700 },
        },
      },
    },
  })
}

export const lightTheme = makeTheme(lightPalette)
export default makeTheme(blackPalette)
