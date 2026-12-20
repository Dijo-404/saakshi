import { Fragment, useEffect, useRef, useState, type ReactNode } from 'react'

const DIAGRAM = `┌─ worker’s phone ───────────────┐                ┌─ lender’s phone ───────────────┐
│ sensors + payout alerts        │                │ Saakshi, Lender role           │
│   -> shift timeline            │ QR code or     │   -> check the signature       │
│   -> confirmed payouts         │ .saakshi file  │   -> check the key attestation │
│   -> 13-week score             │ ──────────────>│   -> check the expiry          │
│   -> signed by a Keystore key  │ when the       │   -> show a verdict            │
│                                │ worker shares  │                                │
└────────────────────────────────┘                └────────────────────────────────┘
  raw data stays here               offline        no internet on either side`.split('\n')

const FLOW = '──────────────'

const STEPS: { title: string; body: ReactNode; marks: [row: number, text: string][] }[] = [
  {
    title: 'The phone witnesses the work.',
    body: (
      <>
        Batched motion sensors and duty-cycled GPS feed an activity classifier, and a rule-based segmenter turns that into a shift timeline:
        riding, drop-off and waiting. The APK ships a rule-based heuristic classifier. The only trained model uses synthetic data and is not in
        the app.
      </>
    ),
    marks: [[1, 'sensors + payout alerts'], [2, '-> shift timeline']],
  },
  {
    title: 'Payouts are caught and confirmed.',
    body: (
      <>
        Notifications from apps the worker picks go through a regex parser that reads English, Hindi, Hinglish and Tamil. An on-phone language
        model can fill gaps, but it is an optional model file the APK ships without, and it has been checked only on an emulator. The worker
        confirms each entry, and the notification text is not kept.
      </>
    ),
    marks: [[3, '-> confirmed payouts']],
  },
  {
    title: 'The passport is signed.',
    body: (
      <>
        Plain Kotlin scores 13 weeks of income and hours the same way every time, in paise and minutes. An Android Keystore key (EC P-256,
        ECDSA-SHA256) signs it. It is valid for 7, 30 (default) or 90 days.
      </>
    ),
    marks: [[4, '-> 13-week score'], [5, '-> signed by a Keystore key'], [8, 'raw data stays here']],
  },
  {
    title: 'The worker shares it',
    body: (
      <>
        as a QR code or a full <code>.saakshi</code> file, only when they choose.
      </>
    ),
    marks: [[2, 'QR code or'], [3, '.saakshi file'], [4, FLOW], [5, 'when the'], [6, 'worker shares'], [8, 'offline']],
  },
  {
    title: 'The lender checks it.',
    body: <>Saakshi in the Lender role checks the signature, the key attestation and the expiry, and shows a verdict.</>,
    marks: [[1, 'Saakshi, Lender role'], [2, '-> check the signature'], [3, '-> check the key attestation'], [4, '-> check the expiry'], [5, '-> show a verdict'], [8, 'no internet on either side']],
  },
]

// Each row split into plain text and marked runs: [text, step | -1].
const ROWS: [string, number][][] = DIAGRAM.map((line, r) => {
  const hits = STEPS.flatMap((s, i) => s.marks.filter(([row]) => row === r).map(([, text]) => [line.indexOf(text), text, i] as const)).sort((a, b) => a[0] - b[0])
  const out: [string, number][] = []
  let at = 0
  for (const [from, text, i] of hits) {
    if (from > at) out.push([line.slice(at, from), -1])
    out.push([text, i])
    at = from + text.length
  }
  if (at < line.length) out.push([line.slice(at), -1])
  return out
})

/** How it works for the worker: a numbered list whose step at mid-screen lights its part of the diagram, which stays in view above. */
export default function Story() {
  const [on, setOn] = useState(0)
  const fig = useRef<HTMLPreElement>(null)
  const list = useRef<HTMLOListElement>(null)

  useEffect(() => {
    const items = [...list.current!.children]
    // A step is current while it crosses a band just above the middle of the window.
    const io = new IntersectionObserver(
      (es) => es.forEach((e) => e.isIntersecting && setOn(items.indexOf(e.target))),
      { rootMargin: '-40% 0px -55% 0px' },
    )
    items.forEach((el) => io.observe(el))
    // The connector flows only while the diagram is on screen.
    const live = new IntersectionObserver(([e]) => fig.current?.classList.toggle('live', e.isIntersecting))
    live.observe(fig.current!)
    return () => (io.disconnect(), live.disconnect())
  }, [])

  // On a narrow screen the diagram scrolls sideways: bring the lit part into view.
  useEffect(() => {
    const pre = fig.current!
    const m = pre.querySelector<HTMLElement>('.m.on')
    if (!m || pre.scrollWidth <= pre.clientWidth) return
    const still = matchMedia('(prefers-reduced-motion: reduce)').matches
    pre.scrollTo({ left: Math.max(0, m.offsetLeft - 16), behavior: still ? 'auto' : 'smooth' })
  }, [on])

  return (
    <figure className="story">
      <pre
        ref={fig}
        className="ascii story-fig"
        tabIndex={0}
        role="img"
        aria-label="Diagram: the worker’s phone turns sensors and payout alerts into a signed passport and shares it as a QR code or .saakshi file; the lender’s phone checks the signature, key attestation and expiry and shows a verdict. Both phones stay offline."
      >
        {ROWS.map((row, r) => (
          <Fragment key={r}>
            {row.map(([text, i], k) =>
              i < 0 ? (
                text
              ) : (
                <span key={k} className={`m${i === on ? ' on' : ''}${text === FLOW ? ' flow' : ''}`}>
                  {text}
                </span>
              ),
            )}
            {r < ROWS.length - 1 && '\n'}
          </Fragment>
        ))}
      </pre>
      <figcaption className="fig-cap">FIG. 02 · From the worker’s phone to the lender’s phone, offline. Scroll the steps to follow it.</figcaption>
      <ol ref={list} className="story-steps">
        {STEPS.map((s, i) => (
          <li key={s.title} className={i === on ? 'on' : ''}>
            <strong>
              {i + 1}. {s.title}
            </strong>{' '}
            {s.body}
          </li>
        ))}
      </ol>
    </figure>
  )
}
