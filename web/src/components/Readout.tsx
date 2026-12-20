import { useEffect, useState } from 'react'
import { booted, readyAt } from '../boot.ts'

/** A two-line status readout under the hero, from real events: first render time and each verifier check (saakshi:checked). */
export default function Readout() {
  const [ready, setReady] = useState(0)
  const [checks, setChecks] = useState<number[]>([])
  useEffect(() => {
    booted.then(() => setReady(readyAt))
    const on = (e: Event) => setChecks((c) => [...c, (e as CustomEvent<number>).detail])
    addEventListener('saakshi:checked', on)
    return () => removeEventListener('saakshi:checked', on)
  }, [])
  const n = checks.length
  return (
    <p className="readout muted">
      <span className="k">status</span>
      <span>page ready {ready ? `in ${ready} ms` : '…'}</span>
      <span>verifier: {n ? `${n} check${n > 1 ? 's' : ''}, last ${checks[n - 1]} ms` : 'loads on first check'}</span>
    </p>
  )
}
