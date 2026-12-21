import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './styles.css'
import App from './App.tsx'

if (!matchMedia('(prefers-reduced-motion: reduce)').matches) {
  import('lenis').then(({ default: Lenis }) => {
    const lenis = new Lenis({ anchors: true })
    const raf = (t: number) => {
      lenis.raf(t)
      requestAnimationFrame(raf)
    }
    requestAnimationFrame(raf)
  })
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)

