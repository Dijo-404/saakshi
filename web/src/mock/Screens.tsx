import { useState, type Dispatch } from 'react'
import QRCode from 'qrcode'
import { core } from '../core.ts'
import { clock, dayMonth, make, rupees, type Lang, type T } from './i18n.ts'
import { answer, match, type Intent } from './voice.ts'
import { noShift, RIDE_MS, SPEED, type Action, type Checked, type Seg, type State } from './state.ts'
import { Frame, Mark, Toggle } from './ui.tsx'

export type P = { s: State; d: Dispatch<Action>; t: T; now: number }

const DAY = 86_400_000
const IST = 330 * 60_000
const istDay = (ms: number) => Math.floor((ms + IST) / DAY)
const dateLong = (ms: number, lang: string) =>
  new Intl.DateTimeFormat(`${lang}-IN`, { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'Asia/Kolkata' }).format(ms)
const hm = (min: number) => [Math.floor(min / 60), min % 60] as const

/* ---------- Shift ---------- */

// Segments of the replayed ride seen so far: replay time runs 20× faster than the page clock.
function replayed(s: State, now: number): Seg[] {
  if (s.replayAt === null) return s.ride
  let t = s.replayAt - RIDE_MS
  const upTo = t + Math.min(RIDE_MS, (now - s.replayAt) * SPEED)
  return (
    [['RIDING', 4], ['DROP_OFF', 2], ['WAITING', 3], ['RIDING', 3]] as const
  ).flatMap(([kind, min]) => {
    const start = t
    t += min * 60_000
    return start < upTo ? [{ kind, start, end: Math.min(t, upTo) }] : []
  })
}

const COLOR = { RIDING: 'var(--mk-orange)', DROP_OFF: 'var(--mk-green)', WAITING: 'var(--mk-highlight)' }

// KeepScreen.kt: the OEM battery steps, in the app's order.
const OEMS: [string, string][] = [
  ['keep_vivo_title', 'keep_vivo'],
  ['keep_xiaomi_title', 'keep_xiaomi'],
  ['keep_oppo_title', 'keep_oppo'],
  ['keep_samsung_title', 'keep_samsung'],
]

function Keep({ d, t, back }: { d: Dispatch<Action>; t: T; back: () => void }) {
  return (
    <div className="mk-col">
      <button className="mk-link mk-left" onClick={back}>← {t.t('keep_back')}</button>
      <h2>{t.t('keep_title')}</h2>
      <p>{t.t('keep_intro')}</p>
      <button className="mk-cta mk-big" onClick={() => d({ type: 'toast', text: 'MOCK MODE: the app opens Android’s battery optimisation setting here.' })}>
        {t.t('keep_battery')}
      </button>
      {OEMS.map(([title, steps]) => (
        <div key={title} className="mk-col mk-tight">
          <h3>{t.t(title)}</h3>
          <p>{t.t(steps)}</p>
        </div>
      ))}
    </div>
  )
}

export function Shift(p: P) {
  const [keep, setKeep] = useState(false)
  return keep ? <Keep d={p.d} t={p.t} back={() => setKeep(false)} /> : <ShiftMain {...p} onKeep={() => setKeep(true)} />
}

function ShiftMain({ s, d, t, now, onKeep }: P & { onKeep: () => void }) {
  const visits = s.work === 'home' || s.work === 'care'
  const label = { RIDING: t.t('shift_riding'), DROP_OFF: t.t('shift_drop_off'), WAITING: visits ? t.t('shift_at_job') : t.t('shift_waiting') }
  const segs = replayed(s, now).filter((g) => istDay(g.start) === istDay(now))
  const mins = (g: Seg) => Math.max(0, Math.round((g.end - g.start) / 60_000))
  const total = segs.reduce((n, g) => n + mins(g), 0)
  const [h, m] = hm(total)
  const on = s.shiftSince !== null
  const [sh, sm] = hm(on ? Math.floor((now - s.shiftSince!) / 60_000) : 0)
  return (
    <div className="mk-col">
      {on ? (
        <>
          <p>
            <strong>{t.t('shift_duration', sh, sm)}</strong>
          </p>
          <p>{t.t('shift_motion', t.t('shift_motion_still'))}</p>
          <button className="mk-ghost" onClick={() => d({ type: 'shift', at: null })}>{t.t('shift_stop')}</button>
        </>
      ) : (
        <button className="mk-cta" onClick={() => d({ type: 'shift', at: now })}>{t.t('shift_start')}</button>
      )}
      {visits && <p className="mk-small">{t.t('shift_visits_note')}</p>}
      {s.work === 'online' && <p className="mk-small">{t.t('shift_payout_only_note')}</p>}
      <button className="mk-link mk-left" onClick={onKeep}>{t.t('keep_title')}</button>
      <p>
        <strong>{t.t('shift_active_today', h, m)}</strong>
      </p>
      {segs.length === 0 ? (
        <p className="mk-muted">{t.t('shift_empty')}</p>
      ) : (
        <>
          <div className="mk-bar" aria-hidden="true">
            {segs.map((g, i) => (
              <span key={i} style={{ flexGrow: Math.max(1, mins(g)), background: COLOR[g.kind] }} />
            ))}
          </div>
          <ul className="mk-segs">
            {segs.map((g, i) => (
              <li key={i} className={s.replayAt !== null && i === segs.length - 1 ? 'mk-live' : ''}>
                <span className="mk-dot" style={{ background: COLOR[g.kind] }} aria-hidden="true" />
                <span className="mk-grow">
                  <strong>{label[g.kind]}</strong>
                  <span className="mk-small">
                    {clock(g.start)}–{clock(g.end)}
                  </span>
                </span>
                <span>{t.t('shift_minutes', mins(g))}</span>
                <Mark>{t.t('shift_demo')}</Mark>
              </li>
            ))}
          </ul>
        </>
      )}
    </div>
  )
}

/* ---------- Earnings ---------- */

// Fictional bank SMS b01 from samples/bank_sms.json; the mock records it exactly like Payout Sim's bank SMS.
const SAMPLE_SMS = 'Rs.1,240.50 credited to A/c XX4821 on 20-12-26 by NEFT from QUICKBITE PAYOUTS. UPI Ref 635214789012. Avl Bal Rs 8,412.10 -Kaveri Bank'

const KIND = { PAYOUT: 'earnings_kind_payout', INCENTIVE: 'earnings_kind_incentive', TIP: 'earnings_kind_tip' } as const

export function bankMatched(s: State): number | null {
  if (!s.bank) return null
  const hit = s.payouts.find((p) => !p.pending && p.source === 'sim' && p.paise === 124050)
  return hit ? hit.id : null
}

function Entry({ p, t, s, matched }: { p: State['payouts'][number]; t: T; s: State; matched?: boolean }) {
  const source = p.source === 'sim' ? t.t('sim_title') : t.t('earnings_sample_history')
  return (
    <div className="mk-entry">
      <span className="mk-grow">
        <span className="mk-line">
          <strong>{t.t(KIND[p.kind])}</strong> <Mark>{t.t('earnings_demo')}</Mark>
          {matched && <span className="mk-mark mk-ok">{t.t('bank_matched')}</span>}
        </span>
        <span className="mk-small">
          {source} · {dayMonth(p.time, s.lang)}, {clock(p.time)}
        </span>
      </span>
      <strong className="mk-money">{rupees(p.paise)}</strong>
    </div>
  )
}

function Chart({ weeks, t, s }: { weeks: { monday: number; paise: number }[]; t: T; s: State }) {
  const max = Math.max(...weeks.map((w) => w.paise), 1)
  const top = weeks.reduce((a, b) => (b.paise > a.paise ? b : a))
  const desc = t.t('earnings_chart_desc', weeks.length, rupees(top.paise), dayMonth(top.monday * DAY, s.lang))
  return (
    <Frame>
      <strong>{t.t('earnings_chart_title')}</strong>
      <svg className="mk-chart" viewBox="0 0 260 100" role="img" aria-label={desc}>
        <defs>
          <pattern id="mk-stripe" width="6" height="6" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
            <rect width="6" height="6" fill="var(--mk-orange)" />
            <rect width="3" height="6" fill="var(--mk-highlight)" />
          </pattern>
        </defs>
        {weeks.map((w, i) => {
          const h = Math.round((w.paise / max) * 96)
          return <rect key={w.monday} x={(13 - weeks.length + i) * 20 + 3} y={100 - h} width="14" height={h} fill="url(#mk-stripe)" />
        })}
      </svg>
      <p className="mk-small">{desc}</p>
      <p className="mk-small">{t.t('earnings_chart_demo')}</p>
    </Frame>
  )
}

export function Earnings({ s, d, t }: P) {
  const pending = s.payouts.filter((p) => p.pending)
  const ledger = s.payouts.filter((p) => !p.pending)
  const matched = bankMatched(s)
  const confirmed = ledger.filter((p) => p.kind === 'PAYOUT').length
  const mondayOf = (ms: number) => {
    const day = istDay(ms)
    return day - (((day + 3) % 7) + 7) % 7
  }
  const byWeek = new Map<number, typeof ledger>()
  for (const p of [...ledger].sort((a, b) => b.time - a.time)) byWeek.set(mondayOf(p.time), [...(byWeek.get(mondayOf(p.time)) ?? []), p])
  const weeks = [...byWeek.entries()].sort((a, b) => b[0] - a[0])
  const chart = weeks.slice(0, 13).map(([monday, rows]) => ({ monday, paise: rows.reduce((n, p) => n + p.paise, 0) })).reverse()
  const access = s.allowed.includes('ACCESS')
  return (
    <div className="mk-col">
      <Frame>
        <strong>{t.t('earnings_access_title')}</strong>
        <p>{t.t('earnings_access_why')}</p>
        {access ? (
          <p className="mk-good">{t.t('earnings_access_on')}</p>
        ) : (
          <>
            <p className="mk-bad">{t.t('earnings_access_off')}</p>
            <button className="mk-ghost" onClick={() => d({ type: 'allow', step: 'ACCESS' })}>{t.t('earnings_allow_access')}</button>
          </>
        )}
      </Frame>
      <Frame>
        <strong>{t.t('earnings_sources')}</strong>
        <div className="mk-entry">
          <span className="mk-grow">{t.t('sim_title')}</span>
        </div>
      </Frame>
      <Frame>
        <strong>{t.t('bank_title')}</strong>
        <p>{t.t('bank_why')}</p>
        <label className="mk-label" htmlFor="mk-sms">{t.t('bank_hint')}</label>
        <textarea id="mk-sms" className="mk-input" rows={4} readOnly value={SAMPLE_SMS} />
        <button className="mk-ghost" onClick={() => d({ type: 'bank', text: t.t(s.bank ? 'bank_duplicate' : 'bank_saved') })}>{t.t('bank_check')}</button>
      </Frame>
      <h3>{t.t('earnings_pending')}</h3>
      {pending.length === 0 && <p>{t.t('earnings_none_pending')}</p>}
      {pending.map((p) => (
        <div key={p.id} className="mk-col mk-tight">
          <Entry p={p} t={t} s={s} />
          <div className="mk-actions">
            <button className="mk-link mk-bad" onClick={() => d({ type: 'settle', id: p.id, ok: false })}>{t.t('earnings_reject')}</button>
            <button className="mk-cta mk-small-btn" onClick={() => d({ type: 'settle', id: p.id, ok: true })}>✓ {t.t('earnings_confirm')}</button>
          </div>
        </div>
      ))}
      <h3>{t.t('earnings_ledger')}</h3>
      {ledger.length === 0 ? <p>{t.t('earnings_ledger_empty')}</p> : <Chart weeks={chart} t={t} s={s} />}
      {confirmed > 0 && <p className="mk-small">{t.p('bank_count', confirmed, matched ? 1 : 0, confirmed)}</p>}
      {weeks.map(([monday, rows]) => (
        <div key={monday} className="mk-col mk-tight">
          <div className="mk-entry">
            <strong className="mk-grow">{t.t('earnings_week_of', dayMonth(monday * DAY, s.lang))}</strong>
            <strong>{rupees(rows.reduce((n, p) => n + p.paise, 0))}</strong>
          </div>
          {rows.map((p) => (
            <Entry key={p.id} p={p} t={t} s={s} matched={p.id === matched} />
          ))}
        </div>
      ))}
    </div>
  )
}

/* ---------- Passport ---------- */

function bandText(t: T, b?: { min?: number; max?: number }) {
  if (!b) return ''
  if (b.min === undefined) return t.t('payload_band_below', rupees(b.max!))
  if (b.max === undefined) return t.t('payload_band_above', rupees(b.min))
  return t.t('payload_band_range', rupees(b.min), rupees(b.max))
}
const money = (t: T, median?: number, band?: { min?: number; max?: number }) => (median !== undefined ? rupees(median) : bandText(t, band))

function download(text: string, name: string) {
  const a = document.createElement('a')
  a.href = URL.createObjectURL(new Blob([text], { type: 'application/octet-stream' }))
  a.download = name
  a.click()
  setTimeout(() => URL.revokeObjectURL(a.href), 1000)
}

export function Passport({ s, d, t }: P) {
  const [busy, setBusy] = useState(false)
  const [failed, setFailed] = useState(false)
  const [flip, setFlip] = useState(false)
  const worked = s.ride.length > 0 || s.history.length > 0
  const [refused, setRefused] = useState(false)
  // Generation steps, each shown when it finishes (the app shows a spinner here).
  const [tick, setTick] = useState<string[]>([])
  const real = noShift(s)
  // With the ride replayed right before it, the sample payout rarely trips the rule here, so mock mode shows it as a labelled example.
  const example = real.length === 0 && s.work !== 'online' ? s.payouts.filter((p) => !p.pending && p.source === 'sim').slice(0, 1) : []
  const flags = real.length ? real : example
  const pending = s.payouts.filter((p) => p.pending).length
  const pp = s.passport

  async function generate() {
    setFailed(false)
    if (!worked) return setRefused(true)
    setRefused(false)
    setBusy(true)
    setTick([])
    try {
      const started = performance.now()
      const c = await core()
      setTick(['load the signer'])
      const made = await c.createDemoPassport({ validDays: s.validDays, band: s.band })
      const ms = Math.round(performance.now() - started)
      setTick((x) => [...x, 'sign with a fresh browser P-256 key'])
      const url = await QRCode.toDataURL(made.qr, { margin: 2, width: 480, errorCorrectionLevel: 'L' })
      setTick((x) => [...x, 'draw the QR'])
      d({ type: 'passport', passport: { ...made, url, ms, validDays: s.validDays, band: s.band } })
      setFlip(false)
    } catch {
      setFailed(true)
    } finally {
      setBusy(false)
    }
  }

  const sum = pp?.payload.summary
  const exp = pp?.payload.expenses
  // Coach.kt rules applied to the signed sample score (band B, cv 312 ‰, 12 weeks, no real integrity events).
  const tips = pp
    ? [
        ...(pending === 0 ? [t.t('coach_ready')] : [t.p('coach_pending', pending)]),
        t.t('coach_steady_a', Math.floor((sum.cvPermille + 9) / 10), 25),
      ]
    : []
  return (
    <div className="mk-col">
      <p>{t.t('passport_intro')}</p>
      <fieldset className="mk-fieldset">
        <legend>{t.t('payload_validity')}</legend>
        <div className="mk-radios">
          {([7, 30, 90] as const).map((n) => (
            <label key={n} className="mk-radio">
              <input type="radio" name="mk-valid" checked={s.validDays === n} onChange={() => d({ type: 'validDays', days: n })} />
              {t.p('payload_days', n)}
            </label>
          ))}
        </div>
      </fieldset>
      <Toggle on={s.band} onChange={(on) => d({ type: 'band', on })} label={t.t('payload_band_toggle')} note={t.t('payload_band_toggle_note')} />
      <button className="mk-cta mk-big" onClick={generate} disabled={busy}>{t.t('passport_generate')}</button>
      {tick.length > 0 && (
        <ol className="mk-ticker" aria-hidden="true">
          {tick.map((x) => (
            <li key={x}>✓ {x}</li>
          ))}
        </ol>
      )}
      {refused && !worked && (
        <Frame tone="error">
          <strong>{t.t('passport_refused')}</strong>
          <p>{t.t('passport_refused_history')}</p>
        </Frame>
      )}
      {failed && <p role="alert" className="mk-bad">{t.t('passport_failed')}</p>}
      {flags.length > 0 && (
        <Frame tone="note">
          <strong>{t.t('anomaly_title')}</strong>
          <p className="mk-small">{t.t('anomaly_note')}</p>
          {example.length > 0 && <p className="mk-mocknote">MOCK MODE: an example. The app shows this when a payout has no shift in the 12 hours before it.</p>}
          {flags.map((p) => (
            <p key={p.id}>
              {t.t('anomaly_no_shift', p.id, dayMonth(p.time, s.lang), 12)} <Mark>{t.t('shift_demo')}</Mark>
              <br />
              <span className="mk-small">{t.t('anomaly_ids', `#${p.id}`)}</span>
            </p>
          ))}
        </Frame>
      )}
      {pp && (
        <>
          <p className="mk-demo-bar">{t.t('passport_demo')}</p>
          <Frame double>
            <div className="mk-entry">
              <strong className="mk-grow">{t.t('passport_card')}</strong>
              <Mark>{t.t('shift_demo')}</Mark>
            </div>
            {!flip ? (
              <img className="mk-qr" src={pp.url} alt={t.t('passport_qr')} width={320} height={320} />
            ) : (
              <div className="mk-rows">
                <div><span>{t.t('passport_weeks')}</span><strong>{sum.weeksCovered}</strong></div>
                <div><span>{t.t('passport_weekly_income')}</span><strong>{money(t, sum.weeklyIncomeMedianPaise, sum.weeklyIncomeBandPaise)}</strong></div>
                <div><span>{t.t('passport_weekly_hours')}</span><strong>{t.t('lender_hours_min', ...hm(sum.weeklyActiveMinMedian))}</strong></div>
                {sum.earningsPerActiveHourPaise !== undefined && (
                  <div><span>{t.t('passport_per_hour')}</span><strong>{rupees(sum.earningsPerActiveHourPaise)}</strong></div>
                )}
                {exp && <div><span>{t.t('payload_net')}</span><strong>{money(t, exp.weeklyNetMedianPaise, exp.weeklyNetBandPaise)}</strong></div>}
                <div><span>{t.t('passport_days')}</span><strong>{sum.daysWorkedTotal}</strong></div>
                <div><span>{t.t('passport_band')}</span><strong>{sum.stabilityBand}</strong></div>
              </div>
            )}
            <button className="mk-link" onClick={() => setFlip(!flip)}>{t.t(flip ? 'passport_flip_qr' : 'passport_flip_details')}</button>
          </Frame>
          <p>{t.t('payload_valid_until_line', dateLong(pp.payload.expiresAt, s.lang))}</p>
          <p className="mk-small">{t.t('passport_generated_in', pp.ms)}</p>
          <button className="mk-ghost" onClick={() => download(pp.file, `${pp.payload.id}.saakshi`)}>{t.t('passport_share')}</button>
          <Frame>
            <div className="mk-entry">
              <strong className="mk-grow">{t.t('coach_title')}</strong>
              <Mark>{t.t('shift_demo')}</Mark>
            </div>
            {tips.map((x) => (
              <p key={x}>· {x}</p>
            ))}
            <p className="mk-small">{t.t('coach_source')}</p>
          </Frame>
        </>
      )}
    </div>
  )
}

/* ---------- Ask (VoiceScreen.kt) ---------- */

const VOICE_LANGS: [Lang, string][] = [['en', 'settings_lang_en'], ['ta', 'settings_lang_ta'], ['hi', 'settings_lang_hi']]
const INTENT: Record<Intent, string> = {
  EARNINGS_TODAY: 'voice_intent_today',
  EARNINGS_WEEK: 'voice_intent_week',
  EARNINGS_MONTH: 'voice_intent_month',
  HOURS_WEEK: 'voice_intent_hours',
  PASSPORT_STATUS: 'voice_intent_passport',
}
const EARNED: Partial<Record<Intent, string>> = { EARNINGS_TODAY: 'voice_earned_today', EARNINGS_MONTH: 'voice_earned_month' }

export function Ask({ s, d, t, now }: P) {
  const [lang, setLang] = useState<Lang>(s.lang)
  const [typed, setTyped] = useState('')
  const [reply, setReply] = useState<{ q: string; intent: Intent | null; text: string } | null>(null)
  function ask() {
    const q = typed.trim()
    if (!q) return
    // VoiceScreen.respond(): the reply is in the language picked here, not the app's.
    const v = make(lang)
    const intent = match(q, lang)
    let text = v.t('voice_help')
    if (intent) {
      const a = answer(intent, { segments: [...s.ride, ...s.history], payouts: s.payouts.filter((p) => !p.pending) }, now)
      text =
        a.kind === 'earned'
          ? v.t(EARNED[intent] ?? 'voice_earned_week', rupees(a.paise))
          : a.kind === 'worked'
            ? v.t('voice_worked_week', Math.floor(a.minutes / 60), a.minutes % 60)
            : a.ready
              ? v.t('voice_passport_ready')
              : v.t('voice_passport_not_ready', v.t('passport_refused_history'))
      if (a.kind !== 'passport' && a.demo) text += ' ' + v.t('voice_demo_suffix')
    }
    setReply({ q, intent, text })
    d({ type: 'say', text })
  }
  return (
    <div className="mk-col">
      <div className="mk-line">
        {VOICE_LANGS.map(([l, k]) => (
          <button key={l} className={`mk-chip${l === lang ? ' mk-on' : ''}`} aria-pressed={l === lang} onClick={() => setLang(l)}>
            {t.t(k)}
          </button>
        ))}
      </div>
      <Frame tone="note">
        <p>{t.t('voice_model_missing_plain')}</p>
      </Frame>
      <button className="mk-mic" disabled>
        {t.t('voice_hold')}
      </button>
      <label className="mk-label" htmlFor="mk-ask">{t.t('voice_type_hint')}</label>
      <input
        id="mk-ask"
        className="mk-input"
        value={typed}
        onChange={(e) => setTyped(e.target.value)}
        onKeyDown={(e) => e.key === 'Enter' && ask()}
        enterKeyHint="send"
        lang={lang}
      />
      <button className="mk-cta mk-big" disabled={!typed.trim()} onClick={ask}>{t.t('voice_ask')}</button>
      {reply && (
        <Frame>
          <p className="mk-small">{t.t('voice_you_asked', reply.q)}</p>
          {reply.intent && <p className="mk-small">{t.t('voice_understood', t.t(INTENT[reply.intent]))}</p>}
          <p className="mk-answer" lang={lang}>{reply.text}</p>
          <p className="mk-mocknote">MOCK MODE: no microphone or speech here. The app hears the question and speaks the answer offline.</p>
        </Frame>
      )}
    </div>
  )
}

/* ---------- Check (Lender) ---------- */

const VECTORS: [string, string][] = [
  ['demo.qr.txt', 'Demo passport (QR)'],
  ['tampered-amount.qr.txt', 'Tampered amount (QR)'],
  ['expired-v2.qr.txt', 'Expired (QR)'],
  ['wrong-key.qr.txt', 'Wrong key (QR)'],
]

const HEAD = { VALID: 'lender_valid', SIGNATURE_OK_KEY_NOT_VERIFIED: 'lender_unverified', EXPIRED: 'payload_expired', INVALID: 'lender_invalid' } as const
const TONE = { VALID: 'ok', SIGNATURE_OK_KEY_NOT_VERIFIED: 'warn', EXPIRED: 'exp', INVALID: 'bad' } as const
const REASON: Record<string, string> = {
  UNREADABLE: 'lender_reason_unreadable',
  UNSUPPORTED: 'lender_reason_unsupported',
  TAMPERED: 'lender_reason_tampered',
  SUBJECT: 'lender_reason_subject',
  FUTURE: 'lender_reason_future',
}

// Report.kt detail(): the line under the verdict.
function detail(t: T, c: Extract<Checked, { verdict: unknown }>, lang: string) {
  const v = c.verdict
  if (v.status === 'VALID') return t.t('lender_valid_detail')
  if (v.status === 'EXPIRED') return v.payload?.expiresAt ? t.t('payload_expired_detail', dateLong(v.payload.expiresAt, lang)) : t.t('payload_expired_short')
  if (v.status === 'SIGNATURE_OK_KEY_NOT_VERIFIED') return t.t(c.file ? 'lender_reason_no_proof' : 'lender_reason_not_attested')
  return t.t(REASON[v.reason] ?? 'lender_reason_unreadable')
}

export const say = (t: T, c: Checked, lang: string) => ('verdict' in c ? `${t.t(HEAD[c.verdict.status])}. ${detail(t, c, lang)}` : t.t('lender_not_passport_title'))

function Result({ c, t, lang, again }: { c: Extract<Checked, { verdict: unknown }>; t: T; lang: string; again: () => void }) {
  const v = c.verdict
  const p = v.payload
  const sum = p?.summary
  const i = p?.integrity
  const e = p?.expenses
  const band = { A: 'lender_band_a', B: 'lender_band_b', C: 'lender_band_c', INSUFFICIENT: 'lender_band_insufficient' } as Record<string, string>
  const period = p?.period ? `${dateLong(Date.parse(p.period.from), lang)} – ${dateLong(Date.parse(p.period.to), lang)}` : ''
  const row = (k: string, val: string | number) => (
    <div key={k}>
      <span>{k}</span>
      <strong>{val}</strong>
    </div>
  )
  return (
    <div className="mk-result">
      {v.demo && (
        <div className="mk-watermark" aria-hidden="true">
          {t.t('lender_demo_data')}
        </div>
      )}
      <div className={`mk-banner mk-${TONE[v.status]}`}>
        <strong>{t.t(HEAD[v.status])}</strong>
        <span>{detail(t, c, lang)}</span>
        {v.demo && <Mark>{t.t('lender_demo_data')}</Mark>}
      </div>
      {v.status === 'INVALID' && <p className="mk-bad"><strong>{t.t('lender_invalid_action')}</strong></p>}
      {v.status === 'SIGNATURE_OK_KEY_NOT_VERIFIED' && !c.file && <p><strong>{t.t('lender_unverified_key')}</strong></p>}
      {v.status === 'EXPIRED' && v.reason && <p><strong>{t.t(c.file ? 'lender_reason_no_proof' : 'lender_reason_not_attested')}</strong></p>}
      {v.status !== 'VALID' && (
        <p className="mk-mocknote">MOCK MODE: green VALID needs the Saakshi app on a real phone. It checks the key’s hardware attestation, which a browser cannot.</p>
      )}
      {v.status !== 'INVALID' && sum && (
        <div className="mk-rows">
          {row(t.t('lender_weekly_income'), money(t, sum.weeklyIncomeMedianPaise, sum.weeklyIncomeBandPaise))}
          {p.disclosure === 'BAND' && <p className="mk-small">{t.t('payload_band_note')}</p>}
          {row(t.t('lender_hours_week'), t.t('lender_hours_min', ...hm(sum.weeklyActiveMinMedian)))}
          {row(t.t('lender_days_worked'), sum.daysWorkedTotal)}
          {row(t.t('lender_band'), sum.stabilityBand)}
          <p className="mk-small">{t.t(band[sum.stabilityBand] ?? 'lender_band_insufficient')}</p>
          {e && row(t.t('payload_fuel', rupees(e.fuelPaisePerKm)), rupees(e.weeklyFuelMedianPaise))}
          {e && row(t.t('payload_distance'), t.t('payload_km', (e.weeklyDistanceMedianM / 1000).toFixed(1)))}
          {e && row(t.t('payload_net'), money(t, e.weeklyNetMedianPaise, e.weeklyNetBandPaise))}
          <hr />
          <strong>{t.t('lender_integrity')}</strong>
          <p className="mk-small">{t.t(i.mockFixes + i.teleports + i.motionMismatchMin + sum.unwitnessedWeeks === 0 ? 'lender_integrity_clean' : 'lender_integrity_some')}</p>
          {row(t.t('lender_mock_fixes'), i.mockFixes)}
          {row(t.t('lender_teleports'), i.teleports)}
          {row(t.t('lender_motion_mismatch'), i.motionMismatchMin)}
          {row(t.t('lender_unwitnessed'), sum.unwitnessedWeeks)}
          <p className="mk-small">{t.t('lender_integrity_help')}</p>
          <hr />
          {row(t.t('lender_period'), period)}
          {row(t.t('lender_weeks'), sum.weeksCovered)}
          {row(t.t('lender_issued'), dateLong(p.issuedAt, lang))}
          {p.expiresAt !== undefined && row(t.t('payload_valid_until'), dateLong(p.expiresAt, lang))}
          {row(t.t('lender_passport_id'), String(p.id).slice(0, 64))}
        </div>
      )}
      <p className="mk-small">{t.t('lender_verified_in', c.ms)}</p>
      <button className="mk-cta" onClick={again}>{t.t('lender_check_another')}</button>
    </div>
  )
}

export function Check({ s, d, t }: P) {
  const [text, setText] = useState('')
  const [scan, setScan] = useState(false)
  const [busy, setBusy] = useState(false)
  const lang = s.lang

  async function check(input: string) {
    setScan(false)
    setBusy(true)
    const started = performance.now()
    let c: Checked
    try {
      const verdict = await (await core()).verifyInput(input.trim())
      c = verdict.reason === 'UNREADABLE' ? { error: true } : { verdict, ms: Math.round(performance.now() - started), file: input.trim().startsWith('{') }
    } catch {
      c = { error: true }
    }
    setBusy(false)
    d({ type: 'checked', checked: c, say: say(t, c, lang) })
    if ('ms' in c) dispatchEvent(new CustomEvent('saakshi:checked', { detail: c.ms }))
  }

  async function vector(name: string) {
    // The test files are this site's own static copies of shared/test-vectors.
    const r = await fetch(`/vectors/${name}`).catch(() => null)
    if (!r?.ok) return d({ type: 'checked', checked: { error: true }, say: t.t('lender_not_passport_title') })
    check(await r.text())
  }

  async function open(f?: File) {
    if (!f) return
    if (f.size > 1_000_000) return d({ type: 'checked', checked: { error: true }, say: t.t('lender_not_passport_title') })
    check(await f.text())
  }

  if (busy) return <p className="mk-col">{t.t('lender_checking')}</p>
  const c = s.checked
  if (c && 'verdict' in c) return <Result c={c} t={t} lang={lang} again={() => d({ type: 'checked', checked: null })} />
  if (c) {
    return (
      <div className="mk-col">
        <Frame>
          <strong>{t.t('lender_not_passport_title')}</strong>
          <p>{t.t('lender_not_passport')}</p>
        </Frame>
        <button className="mk-cta" onClick={() => d({ type: 'checked', checked: null })}>{t.t('lender_check_another')}</button>
      </div>
    )
  }
  return (
    <div className="mk-col">
      <p>{t.t('lender_intro')}</p>
      <button className="mk-cta mk-big" onClick={() => setScan(true)}>{t.t('lender_scan_qr')}</button>
      {scan && (
        <Frame>
          <p>{t.t('lender_point_camera')}</p>
          <p className="mk-mocknote">MOCK MODE: no camera. Pick the QR to scan.</p>
          <div className="mk-col mk-tight">
            {s.passport && (
              <button className="mk-ghost mk-left" onClick={() => check(s.passport!.qr)}>
                Your passport, made in the Passport tab
              </button>
            )}
            {VECTORS.map(([f, label]) => (
              <button key={f} className="mk-ghost mk-left" onClick={() => vector(f)}>
                {label}
              </button>
            ))}
          </div>
          <button className="mk-link" onClick={() => setScan(false)}>{t.t('lender_cancel')}</button>
        </Frame>
      )}
      <label className="mk-ghost mk-file">
        {t.t('lender_open_file')}
        <input type="file" accept=".saakshi,.txt,application/json,text/plain" onChange={(e) => open(e.target.files?.[0])} />
      </label>
      <label className="mk-label" htmlFor="mk-paste">{t.t('lender_paste_hint')}</label>
      <textarea id="mk-paste" className="mk-input" rows={3} value={text} onChange={(e) => setText(e.target.value)} spellCheck={false} placeholder="SAAKSHI1.…" />
      <button className="mk-ghost" disabled={!text.trim()} onClick={() => check(text)}>{t.t('lender_verify')}</button>
    </div>
  )
}

