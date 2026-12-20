import { useEffect, useRef, useState } from 'react'
import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import QRCode from 'qrcode'
import { core } from '../core.ts'

type DemoPassport = { qr: string; file: string }

type Kind = 'RIDING' | 'DROP_OFF' | 'WAITING'
// Shape of the sample ride only; the real replay comes from the app's bundled demo history.
const RIDE: Kind[] = ['WAITING', 'RIDING', 'DROP_OFF', 'WAITING', 'RIDING', 'DROP_OFF', 'RIDING', 'WAITING', 'RIDING', 'DROP_OFF']
const LABEL: Record<Kind, string> = { RIDING: 'Riding', DROP_OFF: 'Drop-off', WAITING: 'Waiting' }

type Stage = 'idle' | 'replaying' | 'replayed' | 'pending' | 'confirmed' | 'signing' | 'passport' | 'error'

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

  const after = (s: Stage) => ['idle', 'replaying', 'replayed', 'pending', 'confirmed', 'signing', 'passport'].indexOf(stage) > ['idle', 'replaying', 'replayed', 'pending', 'confirmed', 'signing', 'passport'].indexOf(s)

  return (
    <div className="demo">
      <ol className="demo-steps">
        <li className={stage === 'idle' || stage === 'replaying' ? 'now' : 'done'}>
          <h3>Replay a sample ride</h3>
          <p>The Shift tab builds a timeline from motion: riding, drop-off and waiting.</p>
          <button onClick={replay} disabled={stage !== 'idle'}>Replay sample ride</button>
        </li>
        <li className={stage === 'replayed' || stage === 'pending' ? 'now' : after('pending') ? 'done' : ''}>
          <h3>Catch the payout</h3>
          <p>A payout notification arrives. The worker confirms it; the text itself is not kept.</p>
          <button onClick={() => setStage('pending')} disabled={stage !== 'replayed'}>Send sample payout</button>
        </li>
        <li className={stage === 'confirmed' || stage === 'signing' ? 'now' : stage === 'passport' ? 'done' : ''}>
          <h3>Generate the passport</h3>
          <p>The demo signs a passport in your browser and shows its QR, marked DEMO.</p>
          <button onClick={generate} disabled={stage !== 'confirmed'}>Generate passport</button>
        </li>
      </ol>

      <div className="phone" role="region" aria-label="Simulated Saakshi app" aria-live="polite">
        <div className="phone-bar">
          <span>Saakshi</span>
          <span className="tag-demo">DEMO</span>
        </div>
        <div className="phone-body">
          <AnimatePresence mode="wait">
            {stage === 'passport' ? (
              <motion.div key="pass" className="screen" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }}>
                <h4>Income Passport</h4>
                <div className="qr-wrap">
                  <img src={qrUrl} alt="QR code of the demo Income Passport" width={240} height={240} />
                  <span className="qr-demo">DEMO</span>
                </div>
                <p className="small">Made from sample data. A lender would see the DEMO label.</p>
                <button onClick={download}>Download .saakshi file</button>
                <button
                  className="ghost"
                  onClick={() => {
                    dispatchEvent(new CustomEvent('saakshi:check', { detail: pass!.qr }))
                    document.getElementById('verify')?.scrollIntoView()
                  }}
                >
                  Check it as a lender
                </button>
                <button className="ghost" onClick={reset}>Start again</button>
              </motion.div>
            ) : stage === 'error' ? (
              <motion.div key="err" className="screen" initial={{ opacity: 0 }} animate={{ opacity: 1 }}>
                <h4>Could not sign the passport</h4>
                <p className="small">{err}</p>
                <button className="ghost" onClick={reset}>Start again</button>
              </motion.div>
            ) : (
              <motion.div key="shift" className="screen" initial={{ opacity: 0 }} animate={{ opacity: 1 }}>
                <h4>Shift</h4>
                {shown === 0 && <p className="small">No shift yet. Replay the sample ride to fill the timeline.</p>}
                <ul className="timeline">
                  {RIDE.slice(0, shown).map((k, i) => (
                    <motion.li key={i} className={`seg seg-${k}`} initial={reduce ? false : { opacity: 0, x: -10 }} animate={{ opacity: 1, x: 0 }}>
                      {LABEL[k]} <span className="tag-demo">DEMO</span>
                    </motion.li>
                  ))}
                </ul>
                <AnimatePresence>
                  {(stage === 'pending' || stage === 'confirmed' || stage === 'signing') && (
                    <motion.div className="notif" initial={reduce ? false : { opacity: 0, y: -16 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }}>
                      <strong>₹1,240.50 PAYOUT (DEMO)</strong>
                      <span>{stage === 'pending' ? 'Pending: confirm it is yours' : 'Confirmed'}</span>
                      {stage === 'pending' && <button onClick={() => setStage('confirmed')}>Confirm</button>}
                    </motion.div>
                  )}
                </AnimatePresence>
                {stage === 'signing' && <p className="small">Signing…</p>}
              </motion.div>
            )}
          </AnimatePresence>
        </div>
      </div>
    </div>
  )
}
