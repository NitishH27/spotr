import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { followSystemTheme } from './lib/theme'

followSystemTheme() // PRD-009: keep "system" in step with the device, and tint the browser bar

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
