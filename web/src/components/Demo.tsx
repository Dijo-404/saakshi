import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react'
import type { Progress } from '../mock/MockApp.tsx'
import Catch from './Catch.tsx'
import Skel from './Skel.tsx'

// The mock app (screens, strings, QR) loads only when the demo comes near, so first paint stays small.
const load = () => import('../mock/MockApp.tsx')
const MockApp = lazy(load)

const START: Progress = { setup: false, role: null, payout: false, bank: false, ride: false, passport: false, warn: false, invalid: false, lang: false }

const STEPS: { title: string; body: string; done: (p: Progress) => boolean }[] = [
  {
    title: 'Set up',
    body: 'Pick a language, then the Tester role and a kind of work. The permission steps are mock: nothing is asked. Tap Start using Saakshi.',
    done: (p) => p.setup && p.role === 'TESTER',
  },
  {
    title: 'A payout arrives',
    body: 'Settings → Payout Sim → Send sample payout. A notification slides in; confirm the ₹1,240.50 DEMO payout in Earnings.',
    done: (p) => p.payout,
  },
  {
    title: 'Match a bank SMS',
    body: 'Payout Sim → Send sample bank SMS. Earnings marks the payout Bank-matched: 1 of 1.',
    done: (p) => p.bank,
  },
  {
    title: 'Replay a ride',
    body: 'Settings → Replay sample ride. At 20× the 12-minute ride takes 36 s. The Shift tab fills with On the move, Drop-off and Waiting, each DEMO.',
    done: (p) => p.ride,
  },
  {
    title: 'Make the passport',
    body: 'Passport → Generate Income Passport. Entries to review shows how a payout with no shift in the 12 h before it is flagged (a labelled example in mock mode). It never blocks the passport.',
    done: (p) => p.passport,
  },
  {
    title: 'Check it as a lender',
    body: 'Check → Scan QR → your passport: yellow SIGNATURE OK · KEY NOT VERIFIED with DEMO DATA. Then Check another → Tampered amount: red INVALID.',
    done: (p) => p.warn && p.invalid,
  },
  {
    title: 'Look around',
    body: 'Ask: type How much did I earn this week? Settings: switch to தமிழ் or हिन्दी, load sample history for the weekly chart, show the performance HUD, or Delete my data.',
    done: (p) => p.lang,
  },
]

export default function Demo() {
  const frame = useRef<HTMLDivElement>(null)
  const [near, setNear] = useState(false)
  const [open, setOpen] = useState(false)
  const [run, setRun] = useState(0)
  const [p, setP] = useState(START)
  const onProgress = useCallback((x: Progress) => setP(x), [])

  useEffect(() => {
    const el = frame.current!
    // Load the app ahead of time; open the phone once most of it is on screen.
    const pre = new IntersectionObserver(([e]) => e.isIntersecting && (setNear(true), load().catch(() => {}), pre.disconnect()), { rootMargin: '800px 0px' })
    const io = new IntersectionObserver(([e]) => e.isIntersecting && (setOpen(true), io.disconnect()), { threshold: 0.35 })
    pre.observe(el)
    io.observe(el)
    return () => (pre.disconnect(), io.disconnect())
  }, [])

  const at = STEPS.findIndex((s) => !s.done(p))

  return (
    <div className="demo">
      <div className="demo-guide">
        <ol className="ast guide" aria-label="Demo steps">
          {STEPS.map((s, i) => {
            const state = s.done(p) ? 'done' : i === at ? 'now' : ''
            return (
              <li key={s.title} className={state} aria-current={state === 'now' ? 'step' : undefined}>
                <strong>
                  {i + 1}. {s.title}
                </strong>
                {state === 'done' && <span className="ok"> done</span>}
                <span className="guide-body">{s.body}</span>
              </li>
            )
          })}
        </ol>
        <div className="row">
          <button
            onClick={() => {
              setRun(run + 1)
              setP(START)
            }}
          >
            Start over
          </button>
        </div>
      </div>

      <div ref={frame} className={`device${open ? ' open' : ''}`}>
        <div className="device-screen" role="region" aria-label="Saakshi app in mock mode">
          {near ? (
            <Catch fallback={<p className="load-fail">The app did not load. Reload the page to try again.</p>}>
              <Suspense fallback={<Skel art="phone" label="Loading the Saakshi app" />}>
                <MockApp key={run} onProgress={onProgress} />
              </Suspense>
            </Catch>
          ) : (
            <Skel art="phone" label="The Saakshi app loads as you scroll near it" />
          )}
        </div>
      </div>
    </div>
  )
}
