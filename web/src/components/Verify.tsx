import { useCallback, useEffect, useRef, useState, type CSSProperties } from 'react'
import { core, type Summary, type Verdict } from '../core.ts'
import Scan, { canScan } from './Scan.tsx'

const SAMPLES = [
  { file: 'valid-v2.saakshi', label: 'Full passport file' },
  { file: 'valid-v2.qr.txt', label: 'QR text' },
  { file: 'demo.qr.txt', label: 'Demo passport' },
  { file: 'tampered-amount.qr.txt', label: 'Tampered amount' },
  { file: 'expired-v2.qr.txt', label: 'Expired' },
  { file: 'wrong-key.qr.txt', label: 'Wrong key' },
]

const VIEW: Record<Verdict['status'], { tone: string; title: string }> = {
  VALID: { tone: 'ok', title: 'VALID' },
  SIGNATURE_OK_KEY_NOT_VERIFIED: { tone: 'warn', title: 'SIGNATURE OK · KEY NOT VERIFIED' },
  EXPIRED: { tone: 'exp', title: 'EXPIRED' },
  INVALID: { tone: 'bad', title: 'INVALID' },
}

type Mode = 'paste' | 'file' | 'camera' | 'samples'
const MODES: [Mode, string][] = [
  ['paste', 'Paste'],
  ['file', 'Open file'],
  ...(canScan ? [['camera', 'Camera'] as [Mode, string]] : []),
  ['samples', 'Sample vectors'],
]

// Display only: paise stay integers; rupees are formatted with integer maths.
const rupees = (paise: number) => `₹${Math.floor(paise / 100).toLocaleString('en-IN')}.${String(paise % 100).padStart(2, '0')}`
const range = (b?: { min?: number; max?: number }) => (b ? `${b.min !== undefined ? rupees(b.min) : '…'} to ${b.max !== undefined ? rupees(b.max) : '…'}` : '')
const km = (m: number) => `${Math.floor(m / 1000)}.${Math.floor((m % 1000) / 100)} km`
const day = (ms: number) => new Date(ms + 330 * 60_000).toISOString().slice(0, 10)
// The core's EXPIRED sentence predates the Rider role becoming "Worker" in 0.4.0; reword it here, not in the core.
const reword = (m: string) => m.replace('the rider', 'the worker')

// Verifier.verify's order (lib/passport/verify.ts). The first failing check is read from the verdict's reason; later ones never ran.
type Tick = [label: string, result: 'ok' | 'fail' | 'skip' | 'note', text: string]
const CHECKS: [string, Verdict['reason'] | null][] = [
  ['read the passport', 'UNREADABLE'],
  ['check its fields', 'UNSUPPORTED'],
  ['check the signature', 'TAMPERED'],
  ['match the key to its subject', 'SUBJECT'],
  ['check the issue date', 'FUTURE'],
  ['check the key attestation', null],
  ['check the expiry', null],
]

function ticks(v: Verdict): Tick[] {
  const failAt = v.status === 'INVALID' ? CHECKS.findIndex(([, r]) => r === v.reason) : -1
  return CHECKS.map(([label], i): Tick => {
    if (failAt >= 0) return i < failAt ? [label, 'ok', 'ok'] : i === failAt ? [label, 'fail', 'failed'] : [label, 'skip', 'not run']
    if (i === 5) return v.reason === '' ? [label, 'ok', 'ok'] : [label, 'note', 'not checked in a browser']
    if (i === 6) return v.status === 'EXPIRED' ? [label, 'fail', 'expired'] : v.payload?.expiresAt === undefined ? [label, 'note', 'none (v1)'] : [label, 'ok', 'ok']
    return [label, 'ok', 'ok']
  })
}

function rows(s?: Summary): [string, string][] {
  if (!s) return []
  const out: [string, string][] = []
  if (s.weeklyIncomeMedianPaise !== undefined) out.push(['Weekly income (median)', rupees(s.weeklyIncomeMedianPaise)])
  if (s.incomeBandPaise) out.push(['Weekly income (range chosen by worker)', range(s.incomeBandPaise)])
  out.push(['Stability band', s.stabilityBand])
  out.push(['Weeks covered', `${s.weeks} (${s.periodFrom} to ${s.periodTo})`])
  out.push(['Work time a week (median)', `${Math.floor(s.weeklyActiveMinMedian / 60)} h ${s.weeklyActiveMinMedian % 60} min`])
  out.push(['Days worked', String(s.daysWorkedTotal)])
  if (s.earningsPerActiveHourPaise !== undefined) out.push(['Earnings per work hour', rupees(s.earningsPerActiveHourPaise)])
  if (s.fuelPaisePerKm !== undefined) out.push(['Fuel cost (worker’s estimate)', `${rupees(s.fuelPaisePerKm)}/km`])
  if (s.weeklyDistanceMedianM !== undefined) out.push(['Distance a week (median)', km(s.weeklyDistanceMedianM)])
  if (s.weeklyFuelMedianPaise !== undefined) out.push(['Fuel a week (median)', rupees(s.weeklyFuelMedianPaise)])
  if (s.weeklyNetMedianPaise !== undefined) out.push(['Net income a week (median)', rupees(s.weeklyNetMedianPaise)])
  if (s.netBandPaise) out.push(['Net income a week (range)', range(s.netBandPaise)])
  if (s.restoredWeeks > 0) out.push(['Weeks restored from a backup made with another key', String(s.restoredWeeks)])
  out.push(['Weeks with income but under 1 h of work', String(s.unwitnessedWeeks)])
  out.push(['Mock location fixes', String(s.mockFixes)])
  out.push(['Teleports', String(s.teleports)])
  out.push(['Motion mismatch', `${s.motionMismatchMin} min`])
  out.push(['Issued', day(s.issuedAt)])
  if (s.expiresAt !== undefined) out.push(['Valid until', day(s.expiresAt)])
  return out
}

export default function Verify() {
  const [mode, setMode] = useState<Mode>('paste')
  const [pick, setPick] = useState('')
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [res, setRes] = useState<Verdict | null>(null)
  const [err, setErr] = useState('')
  const [steps, setSteps] = useState<Tick[]>([])
  const [ms, setMs] = useState(0)
  const [copied, setCopied] = useState('')
  const box = useRef<HTMLDivElement>(null)

  async function check(input: string) {
    setBusy(true)
    setErr('')
    setRes(null)
    setCopied('')
    setSteps([])
    try {
      // Each line appears once its real step is done: loading the verifier, then the checks.
      const t0 = performance.now()
      const c = await core()
      const t1 = performance.now()
      setSteps([['load the verifier', 'ok', `ok, ${Math.round(t1 - t0)} ms`]])
      const v = await c.verifyInput(input.trim())
      const took = Math.round(performance.now() - t1)
      setSteps((s) => [...s, ...ticks(v)])
      setMs(took)
      setRes(v)
      dispatchEvent(new CustomEvent('saakshi:checked', { detail: took }))
    } catch (e) {
      setErr(e instanceof Error ? e.message : String(e))
    } finally {
      setBusy(false)
    }
  }

  // The demo flow hands its freshly made QR here ("Check it as a lender").
  useEffect(() => {
    const on = (e: Event) => {
      const t = (e as CustomEvent<string>).detail
      setMode('paste')
      setText(t)
      // Keyboard users land on the verdict, not back in the demo.
      check(t).then(() => box.current?.focus({ preventScroll: true }))
    }
    addEventListener('saakshi:check', on)
    return () => removeEventListener('saakshi:check', on)
  }, [])

  const scanned = useCallback((t: string) => {
    setText(t)
    check(t)
  }, [])

  async function sample(name: string) {
    setPick(name)
    const t = await (await fetch(`/vectors/${name}`)).text()
    setText(t)
    check(t)
  }

  async function upload(f: File | undefined) {
    if (!f) return
    if (f.size > 1_000_000) return setErr('That file is too big to be a passport.')
    const t = await f.text()
    setText(t)
    check(t)
  }

  const view = res && VIEW[res.status]
  const details = res ? rows(res.summary) : []

  async function copy() {
    if (!res || !view) return
    const text = [
      `Saakshi passport: ${view.title}`,
      res.message && (res.status === 'EXPIRED' ? reword(res.message) : res.message),
      res.demo && 'DEMO DATA: made from demo data.',
      ...details.map(([k, v]) => `${k}: ${v}`),
      res.subject && `Key ${res.subject}`,
      'Checked in a web browser, which does not check the key attestation.',
    ]
      .filter(Boolean)
      .join('\n')
    try {
      await navigator.clipboard.writeText(text)
      setCopied('Copied')
    } catch {
      setCopied('Could not copy')
    }
  }

  return (
    <div className="verify">
      <div>
        <div className="seg-ctl" role="group" aria-label="How to give the passport">
          {MODES.map(([m, label]) => (
            <button key={m} aria-pressed={mode === m} onClick={() => setMode(m)}>
              {label}
            </button>
          ))}
        </div>
        <div className="pane">
          {mode === 'paste' && (
            <>
              <label htmlFor="qrtext">QR text or a .saakshi file’s contents</label>
              <textarea id="qrtext" rows={5} value={text} onChange={(e) => setText(e.target.value)} placeholder="SAAKSHI1.…" spellCheck={false} />
              <div className="row">
                <button className="primary" onClick={() => check(text)} disabled={!text.trim() || busy}>Check passport</button>
              </div>
            </>
          )}
          {mode === 'file' && (
            <>
              <p>Open a <code>.saakshi</code> file a worker shared with you. It is read in this page only.</p>
              <div className="row">
                <label className="btn primary file-btn">
                  Choose a .saakshi file
                  <input type="file" accept=".saakshi,.txt,application/json,text/plain" onChange={(e) => upload(e.target.files?.[0])} />
                </label>
              </div>
            </>
          )}
          {mode === 'camera' && <Scan onText={scanned} />}
          {mode === 'samples' && (
            <fieldset className="radios-wrap">
              <legend>Test vectors from the app’s shared tests</legend>
              <div className="radios">
                {SAMPLES.map((s) => (
                  <label key={s.file} className="radio">
                    <input type="radio" name="sample" value={s.file} checked={pick === s.file} disabled={busy} onChange={() => sample(s.file)} />
                    <span>{s.label}</span>
                    <span className="muted">{s.file}</span>
                  </label>
                ))}
              </div>
            </fieldset>
          )}
        </div>
      </div>

      <div className="verdict" aria-live="polite" ref={box} tabIndex={-1}>
        {res?.demo && (
          <div className="watermark" aria-hidden="true">
            {'DEMO DATA '.repeat(400)}
          </div>
        )}
        {steps.length > 0 && (
          <ol className="tick" aria-hidden="true">
            {steps.map(([label, r, text], i) => (
              <li key={label} style={{ '--i': i } as CSSProperties}>
                <span>{label}</span>
                <span className="lead" />
                <span className={`t-${r}`}>
                  {r === 'ok' ? '✓ ' : r === 'fail' ? '✗ ' : ''}
                  {text}
                </span>
              </li>
            ))}
          </ol>
        )}
        {busy && <p>Checking…</p>}
        {err && <p role="alert">{err}</p>}
        {!busy && !err && !res && <p className="muted">The verdict shows here. Nothing you paste leaves this page.</p>}
        {res && view && (
          <>
            <h3>
              <span className={`run run-${view.tone}`}>{view.title}</span>
            </h3>
            {res.message && <p>{res.status === 'EXPIRED' ? reword(res.message) : res.message}</p>}
            {res.demo && (
              <p>
                <span className="run run-demo">DEMO DATA</span> This passport was made from demo data.
              </p>
            )}
            {res.subject && <p className="muted">Key {res.subject}</p>}
            <p className="muted">Checked in {ms} ms in this browser.</p>
            {details.length > 0 && (
              <dl>
                {details.map(([k, v]) => (
                  <div key={k}>
                    <dt>{k}</dt>
                    <dd>{v}</dd>
                  </div>
                ))}
              </dl>
            )}
            <div className="row">
              <button onClick={copy}>
                {copied === 'Copied' && (
                  <span className="tickmark" aria-hidden="true">
                    ✓
                  </span>
                )}
                {copied || 'Copy the verdict'}
              </button>
            </div>
          </>
        )}
      </div>
    </div>
  )
}
