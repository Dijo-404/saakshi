import { useCallback, useEffect, useState } from 'react'
import { core, type Summary, type Verdict } from '../core.ts'
import Scan from './Scan.tsx'

const SAMPLES = [
  { file: 'valid-v2.saakshi', label: 'Full passport file' },
  { file: 'valid-v2.qr.txt', label: 'QR text' },
  { file: 'demo.qr.txt', label: 'Demo passport' },
  { file: 'tampered-amount.qr.txt', label: 'Tampered amount' },
  { file: 'expired-v2.qr.txt', label: 'Expired' },
  { file: 'wrong-key.qr.txt', label: 'Wrong key' },
]

const VIEW: Record<Verdict['status'], { tone: string; title: string }> = {
  VALID: { tone: 'ok', title: 'Valid' },
  SIGNATURE_OK_KEY_NOT_VERIFIED: { tone: 'warn', title: 'Signature OK · key not verified' },
  EXPIRED: { tone: 'exp', title: 'Expired' },
  INVALID: { tone: 'bad', title: 'Invalid' },
}

// Display only: paise stay integers; rupees are formatted with integer maths.
const rupees = (paise: number) => `₹${Math.floor(paise / 100).toLocaleString('en-IN')}.${String(paise % 100).padStart(2, '0')}`
const range = (b?: { min?: number; max?: number }) => (b ? `${b.min !== undefined ? rupees(b.min) : '…'} to ${b.max !== undefined ? rupees(b.max) : '…'}` : '')
const day = (ms: number) => new Date(ms + 330 * 60_000).toISOString().slice(0, 10)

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
  out.push(['Mock location fixes', String(s.mockFixes)])
  out.push(['Issued', day(s.issuedAt)])
  if (s.expiresAt !== undefined) out.push(['Valid until', day(s.expiresAt)])
  return out
}

export default function Verify() {
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [res, setRes] = useState<Verdict | null>(null)
  const [err, setErr] = useState('')

  async function check(input: string) {
    setBusy(true)
    setErr('')
    setRes(null)
    try {
      setRes(await (await core()).verifyInput(input.trim()))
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
      setText(t)
      check(t)
    }
    addEventListener('saakshi:check', on)
    return () => removeEventListener('saakshi:check', on)
  }, [])

  const scanned = useCallback((t: string) => {
    setText(t)
    check(t)
  }, [])

  async function sample(name: string) {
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

  return (
    <div className="verify">
      <div className="verify-in">
        <label htmlFor="qrtext">Paste QR text or a .saakshi file’s contents</label>
        <textarea id="qrtext" rows={5} value={text} onChange={(e) => setText(e.target.value)} placeholder="SAAKSHI1.…" spellCheck={false} />
        <div className="row">
          <button onClick={() => check(text)} disabled={!text.trim() || busy}>Check passport</button>
          <label className="file-btn">
            Open a .saakshi file
            <input type="file" accept=".saakshi,.txt,application/json,text/plain" onChange={(e) => upload(e.target.files?.[0])} />
          </label>
        </div>
        <Scan onText={scanned} />
        <p className="small">Or try a sample from the app’s test vectors:</p>
        <div className="chips">
          {SAMPLES.map((s) => (
            <button key={s.file} className="chip" onClick={() => sample(s.file)} disabled={busy}>
              {s.label}
            </button>
          ))}
        </div>
      </div>

      <div className={`verdict ${view ? view.tone : ''}`} aria-live="polite">
        {busy && <p>Checking…</p>}
        {err && <p role="alert">{err}</p>}
        {!busy && !err && !res && <p className="small">The result shows here. Nothing you paste leaves this page.</p>}
        {res && view && (
          <>
            {res.demo && <div className="watermark" aria-hidden="true">DEMO DATA</div>}
            <h3>{view.title}</h3>
            {res.message && <p className="reason">{res.message}</p>}
            {res.demo && <p className="demo-note">This passport was made from demo data.</p>}
            {res.subject && <p className="small">Key {res.subject}</p>}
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
          </>
        )}
      </div>
    </div>
  )
}
