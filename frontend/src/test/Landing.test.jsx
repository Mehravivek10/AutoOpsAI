import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { ThemeProvider } from '@mui/material/styles'
import theme from '../theme/theme'
import Landing from '../pages/Landing'
import { useAuthStore } from '../store/authStore'
import { afterEach, describe, expect, it } from 'vitest'

describe('Landing', () => {
  afterEach(() => {
    cleanup()
    useAuthStore.setState({ session: null, initialized: false })
  })
  it('renders the primary product actions', () => {
    render(<ThemeProvider theme={theme}><MemoryRouter><Landing /></MemoryRouter></ThemeProvider>)
    expect(screen.getByRole('heading', { name: 'Monitor your critical APIs.' })).toBeInTheDocument()
  })
  it('links back to the workspace for a signed-in visitor', () => {
    useAuthStore.setState({ session: { accessToken: 'test', username: 'test' }, initialized: true })
    render(<ThemeProvider theme={theme}><MemoryRouter><Landing /></MemoryRouter></ThemeProvider>)
    expect(screen.getByRole('link', { name: 'Dashboard', exact: true })).toHaveAttribute('href', '/dashboard')
  })
})
