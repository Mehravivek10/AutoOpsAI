import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@fontsource/inter/400.css'
import '@fontsource/inter/500.css'
import '@fontsource/inter/600.css'
import '@fontsource/inter/700.css'
import '@fontsource/jetbrains-mono/400.css'
import '@fontsource/jetbrains-mono/600.css'
import './index.css'
import App from './App.jsx'

// Remove credentials left by releases that stored browser tokens persistently.
try {
  for (const key of ['autoops_access_token', 'autoops_refresh_token', 'autoops_user']) {
    localStorage.removeItem(key)
  }
} catch {
  // The session flow only needs cookies and in-memory state.
}

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
