import { useEffect, useRef, useState } from 'react'
import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import QRCode from 'qrcode'
import { core } from '../core.ts'

type DemoPassport = { qr: string; file: string }

type Kind = 'RIDING' | 'DROP_OFF' | 'WAITING'
// Shape of the sample ride only; the real replay comes from the app's bundled demo history.
const RIDE: Kind[] = ['WAITING', 'RIDING', 'DROP_OFF', 'WAITING', 'RIDING', 'DROP_OFF', 'RIDING', 'WAITING', 'RIDING', 'DROP_OFF']

type Stage = 'idle' | 'replaying' | 'replayed' | 'pending' | 'confirmed' | 'signing' | 'passport' | 'error'
const ORDER: Stage[] = ['idle', 'replaying', 'replayed', 'pending', 'confirmed', 'signing', 'passport']

// Subtle only: fade with an 8px slide, no springs.
const fade = { initial: { opacity: 0, y: 8 }, animate: { opacity: 1, y: 0 }, transition: { duration: 0.2 } }

export default function Demo() {
  const [stage, setStage] = useState<Stage>('idle')
  const [shown, setShown] = useState(0)
  const [qrUrl, setQrUrl] = useState('')
  const [pass, setPass] = useState<DemoPassport | null>(null)
  const [err, setErr] = useState('')
  const reduce = useReducedMotion()
  const timer = useRef<number>(0)

  useEffect(() => () => clearInterval(timer.current), [])

  function replay() {
    setStage('replaying')
    setShown(reduce ? RIDE.length : 0)
    if (reduce) return setStage('replayed')
    timer.current = window.setInterval(() => {
      setShown((n) => {
        if (n + 1 >= RIDE.length) {
          clearInterval(timer.current)
          setStage('replayed')
        }
        return n + 1
      })
    }, 280)
  }

  async function generate() {
    setStage('signing')
    try {
      const p = await (await core()).createDemoPassport()
      setPass(p)
      setQrUrl(await QRCode.toDataURL(p.qr, { margin: 2, width: 480, errorCorrectionLevel: 'L' }))
      setStage('passport')
    } catch (e) {
      setErr(e instanceof Error ? e.message : String(e))
      setStage('error')
    }
  }

  function download() {
    if (!pass) return
    const blob = new Blob([pass.file], { type: 'application/octet-stream' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = 'demo-passport.saakshi'
    a.click()
    setTimeout(() => URL.revokeObjectURL(a.href), 1000)
  }

  function reset() {
    clearInterval(timer.current)
    setStage('idle')
    setShown(0)
    setPass(null)
    setQrUrl('')
  }

  const at = ORDER.indexOf(stage)
  // Each step is "now" between its first and last stage, "done" after.
  const step = (from: Stage, to: Stage) => (at > ORDER.indexOf(to) ? 'done' : at >= ORDER.indexOf(from) ? 'now' : '')
  const mark = (s: string) => (s === 'done' ? '[x]' : s === 'now' ? '[>]' : '[ ]')
  const s1 = step('idle', 'replaying')
  const s2 = step('replayed', 'pending')
  const s3 = step('confirmed', 'signing')

  return (
    <div className="demo">
      <ol className="steps" aria-label="Demo steps">
        <li className={s1}>
          <h3><span className="mark">{mark(s1)}</span> 1. Replay a sample ride</h3>
          <p>The Shift tab builds a timeline from motion: riding, drop-off and waiting.</p>
          <button className={s1 === 'now' ? 'primary' : ''} onClick={replay} disabled={stage !== 'idle'}>Replay sample ride</button>
        </li>
        <li className={s2}>
          <h3><span className="mark">{mark(s2)}</span> 2. Catch the payout</h3>
          <p>A payout notification arrives. The worker confirms it; the text itself is not kept.</p>
          <button className={stage === 'replayed' ? 'primary' : ''} onClick={() => setStage('pending')} disabled={stage !== 'replayed'}>Send sample payout</button>
        </li>
        <li className={s3}>
          <h3><span className="mark">{mark(s3)}</span> 3. Generate the passport</h3>
          <p>This page signs a passport with a fresh browser key and shows its QR, marked DEMO.</p>
          <button className={stage === 'confirmed' ? 'primary' : ''} onClick={generate} disabled={stage !== 'confirmed'}>Generate passport</button>
        </li>
      </ol>

      <div className="phone" role="region" aria-label="Simulated Saakshi app" aria-live="polite">
        <div className="phone-bar">
          <span>Saakshi</span>
          <span className="run run-demo">DEMO MODE</span>
        </div>
        <div className="phone-body">
          <AnimatePresence mode="wait">
            {stage === 'passport' ? (
              <motion.div key="pass" className="screen" {...(reduce ? {} : fade)}>
                <h4>Income Passport</h4>
                <div className="qr-wrap">
                  <img src={qrUrl} alt="QR code of the demo Income Passport" width={240} height={240} />
                  <span className="run run-demo">DEMO</span>
                </div>
                <p className="muted">Made from sample data. A lender would see the DEMO label.</p>
                <button className="primary" onClick={() => {
                  dispatchEvent(new CustomEvent('saakshi:check', { detail: pass!.qr }))
                  document.getElementById('verify')?.scrollIntoView()
                }}>Check it as a lender</button>
                <button onClick={download}>Download .saakshi file</button>
                <button onClick={reset}>Start again</button>
              </motion.div>
            ) : stage === 'error' ? (
              <motion.div key="err" className="screen" {...(reduce ? {} : fade)}>
                <h4>Could not sign the passport</h4>
                <p role="alert">{err}</p>
                <button onClick={reset}>Start again</button>
              </motion.div>
            ) : (
              <motion.div key="shift" className="screen" {...(reduce ? {} : fade)}>
                <h4>Shift</h4>
                {shown === 0 && <p className="muted">No shift yet. Replay the sample ride to fill the timeline.</p>}
                {shown > 0 && (
                  <ul className="timeline">
                    {RIDE.slice(0, shown).map((k, i) => (
                      <li key={i} className={`seg${i === shown - 1 && stage === 'replaying' ? ' active' : ''}`}>
                        <span>{k}</span>
                        <span className="run run-demo">DEMO</span>
                      </li>
                    ))}
                  </ul>
                )}
                {(stage === 'pending' || stage === 'confirmed' || stage === 'signing') && (
                  <motion.div className="notif" {...(reduce ? {} : fade)}>
                    <strong>₹1,240.50 PAYOUT (DEMO)</strong>
                    <span className={stage === 'pending' ? '' : 'ok'}>{stage === 'pending' ? 'Pending: confirm it is yours' : 'Confirmed'}</span>
                    {stage === 'pending' && <button className="primary" onClick={() => setStage('confirmed')}>Confirm</button>}
                  </motion.div>
                )}
                {stage === 'signing' && <p>Signing…</p>}
              </motion.div>
            )}
          </AnimatePresence>
        </div>
      </div>
    </div>
  )
}
