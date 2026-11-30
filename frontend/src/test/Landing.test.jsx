import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { ThemeProvider } from '@mui/material/styles'
import theme from '../theme/theme'
import Landing from '../pages/Landing'
import { describe, expect, it } from 'vitest'

describe('Landing', () => {
  it('renders the primary product actions', () => {
    render(<ThemeProvider theme={theme}><MemoryRouter><Landing /></MemoryRouter></ThemeProvider>)
    expect(screen.getByText(/Monitor resources/i)).toBeInTheDocument()
  })
})
