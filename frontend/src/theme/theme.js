import { createTheme } from '@mui/material/styles'
import { porcelainOrchid } from './palette'
import typography, { monoFamily, sansFamily } from './typography'

function surfaceTokens(palette) {
  return {
    '--ops-canvas': palette.background.default,
    '--ops-panel': palette.background.paper,
    '--ops-rail': palette.background.rail,
    '--ops-sidebar': palette.background.sidebar,
    '--ops-edge': palette.divider,
    '--ops-control-edge': palette.controlBorder,
    '--ops-ink': palette.text.primary,
    '--ops-muted': palette.text.secondary,
    '--ops-action': palette.primary.main,
    '--ops-action-ink': palette.primary.contrastText,
    '--ops-action-hover': palette.primary.dark,
    '--ops-selected': palette.action.selected,
    '--ops-unknown': palette.unknown,
    '--ops-up': palette.success.main,
    '--ops-warn': palette.warning.main,
    '--ops-down': palette.error.main,
    ...Object.fromEntries(Object.entries(palette.chart).map(([name, color]) => [`--ops-chart-${name}`, color])),
    '--ops-font-sans': sansFamily,
    '--ops-font-mono': monoFamily,
  }
}

function makeTheme(palette) {
  return createTheme({
    palette,
    typography,
    shape: { borderRadius: 8 },
    components: {
      MuiCssBaseline: {
        styleOverrides: {
          html: surfaceTokens(palette),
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
          root: { borderRadius: 6, paddingInline: 16, minHeight: 40 },
          outlined: { borderColor: palette.controlBorder },
        },
      },
      MuiCard: {
        styleOverrides: {
          root: { border: `1px solid ${palette.divider}`, boxShadow: 'none' },
        },
      },
      MuiPaper: {
        styleOverrides: {
          root: { backgroundImage: 'none' },
        },
      },
      MuiDialog: {
        styleOverrides: {
          paper: { border: `1px solid ${palette.divider}`, boxShadow: 'none' },
        },
      },
      MuiTextField: {
        defaultProps: { size: 'small' },
      },
      MuiOutlinedInput: {
        styleOverrides: {
          root: {
            borderRadius: 6,
            backgroundColor: palette.background.paper,
            '& .MuiOutlinedInput-notchedOutline': { borderColor: palette.controlBorder },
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

export default makeTheme(porcelainOrchid)
