import type { ReactNode } from 'react'
import type { Tab } from './state.ts'

export const Mark = ({ children }: { children: ReactNode }) => <span className="mk-mark">{children}</span>

export const Frame = ({ children, double, tone }: { children: ReactNode; double?: boolean; tone?: string }) => (
  <div className={`mk-frame${double ? ' mk-double' : ''}${tone ? ` mk-${tone}` : ''}`}>{children}</div>
)

export function Choice({ on, name, onPick, title, about }: { on: boolean; name: string; onPick: () => void; title: ReactNode; about?: ReactNode }) {
  return (
    <label className="mk-choice">
      <input type="radio" name={name} checked={on} onChange={onPick} />
      <span>
        <strong>{title}</strong>
        {about && <span className="mk-about">{about}</span>}
      </span>
    </label>
  )
}

export function Toggle({ on, onChange, label, note }: { on: boolean; onChange: (on: boolean) => void; label: ReactNode; note?: ReactNode }) {
  return (
    <div className="mk-toggle-row">
      <label className="mk-toggle">
        <span>{label}</span>
        <input type="checkbox" role="switch" checked={on} onChange={(e) => onChange(e.target.checked)} />
      </label>
      {note && <p className="mk-small">{note}</p>}
    </div>
  )
}

// Line icons in the spirit of the app's bottom bar (Material symbols, redrawn).
const PATHS: Record<Tab, string> = {
  SHIFT: 'M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zm0 4v5l3 2',
  EARNINGS: 'M4 20h16M7 16V9m5 7V5m5 11v-5',
  PASSPORT: 'M7 3h10a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zm2 4h6v4H9zm0 7h6m-6 3h4',
  ASK: 'M5 4h14a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-8l-4 4v-4H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zm3 5h8m-8 3h5',
  VERIFY: 'M12 3l7 3v5c0 4.5-3 8-7 10c-4-2-7-5.5-7-10V6zm-3 9l2 2l4-4',
  SETTINGS: 'M4 7h9m4 0h3M4 17h3m4 0h9M15 5v4M9 15v4',
}

export const Icon = ({ tab }: { tab: Tab }) => (
  <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round">
    <path d={PATHS[tab]} />
  </svg>
)
