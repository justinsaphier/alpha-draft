import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@fontsource/ibm-plex-sans/400.css'
import '@fontsource/ibm-plex-sans/500.css'
import '@fontsource/ibm-plex-sans/600.css'
import '@fontsource/ibm-plex-sans/700.css'
import '@fontsource/ibm-plex-mono/400.css'
import '@fontsource/ibm-plex-mono/500.css'
import { BrowserRouter } from 'react-router'
import './index.css'
import App from './App.jsx'
import { applyTheme, savedTheme } from './hooks/useTheme.js'
import { wakeServer } from './services/api.js'

// Apply the saved theme before the first paint, so a light-theme user never sees a dark flash.
applyTheme(savedTheme())

// The free server sleeps when nobody uses it. Knocking now starts it waking while the page loads.
wakeServer()

// useTransitions={false}: a page whose code is still loading shows its skeleton straight away,
// instead of the old page staying up with no sign that the click worked.
createRoot(document.getElementById('root')).render(
  <StrictMode>
    <BrowserRouter useTransitions={false}>
      <App />
    </BrowserRouter>
  </StrictMode>,
)
