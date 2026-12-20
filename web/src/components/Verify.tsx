import { useState } from 'react'
import { core, type VerifyResult } from '../core.ts'

const SAMPLES = [
  { file: 'valid-v2.saakshi', label: 'Full passport file' },
  { file: 'valid-v2.qr.txt', label: 'QR text' },
  { file: 'demo.qr.txt', label: 'Demo passport' },
  { file: 'tampered-amount.qr.txt', label: 'Tampered amount' },
  { file: 'expired-v2.qr.txt', label: 'Expired' },
  { file: 'wrong-key.qr.txt', label: 'Wrong key' },
]

const VIEW: Record<VerifyResult['status'], { tone: string; title: string }> = {
  VALID: { tone: 'ok', title: 'Valid' },
  SIGNATURE_OK_KEY_NOT_VERIFIED: { tone: 'warn', title: 'Signature OK · key not verified' },
  EXPIRED: { tone: 'warn', title: 'Expired' },
  INVALID: { tone: 'bad', title: 'Invalid' },
}

function rows(v: unknown): [string, string][] {
  if (!v || typeof v !== 'object') return []
  return Object.entries(v as Record<string, unknown>)
    .filter(([, x]) => x === null || ['string', 'number', 'boolean'].includes(typeof x))
    .map(([k, x]) => [k, String(x)])
}

export default function Verify() {
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [res, setRes] = useState<VerifyResult | null>(null)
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
  const details = res ? rows(res.summary ?? res.payload) : []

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
            {res.reason && <p className="reason">{res.reason}</p>}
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
