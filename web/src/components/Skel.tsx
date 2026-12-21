// A box-drawing placeholder with a 1px scan line, shown while a lazy chunk loads (no spinner).
const ART = {
  card: [
    '┌────────────────────────────┐',
    '│ ▀▀▀▀▀▀▀▀▀▀▀▀▀▀   ┌───────┐ │',
    '│                  │ ░░░░░ │ │',
    '│ ░░░░░░░░░░       │ ░░░░░ │ │',
    '│ ░░░░░░░░░░░░     │ ░░░░░ │ │',
    '│                  └───────┘ │',
    '│ ████ ░░░░░░                │',
    '└────────────────────────────┘',
  ],
  phone: [
    '┌──────────────────────┐',
    '│ ░░░░░░░ | ░░░░░░     │',
    '├──────────────────────┤',
    '│ ████████████████████ │',
    '│                      │',
    '│ ░░░░░░░░░░░░░░░      │',
    '│ ░░░░░░░░░░           │',
    '│                      │',
    '│ ░░░░░░░░░░░░░░░░     │',
    '├──────────────────────┤',
    '│ ░░  ░░  ░░  ░░  ░░   │',
    '└──────────────────────┘',
  ],
}

export default function Skel({ art, label }: { art: keyof typeof ART; label: string }) {
  return (
    <div className="skel">
      <pre aria-hidden="true">{ART[art].join('\n')}</pre>
      <span className="sr">{label}</span>
    </div>
  )
}
