// A browser clone of the Saakshi app in MOCK MODE: the app's own strings and flows, sample data only, nothing sent anywhere.
import { useEffect, useLayoutEffect, useMemo, useReducer, useRef, useState, type Dispatch } from 'react'
import './mock.css'
import { clock, make, type Lang, type T } from './i18n.ts'
import { initial, reduce, ROLES, RIDE_MS, SPEED, steps, TABS, WORKS, type Action, type Role, type State, type Step, type Tab } from './state.ts'
import { Ask, bankMatched, Check, Earnings, Passport, Shift, type P } from './Screens.tsx'
import { Choice, Frame, Icon, Toggle } from './ui.tsx'

export type Progress = { setup: boolean; role: Role | null; payout: boolean; bank: boolean; ride: boolean; passport: boolean; warn: boolean; invalid: boolean; lang: boolean }

const LANGS: [Lang, string][] = [['en', 'settings_lang_en'], ['ta', 'settings_lang_ta'], ['hi', 'settings_lang_hi']]
const ROLE_KEY: Record<Role, [string, string]> = {
  RIDER: ['role_rider', 'role_rider_about'],
  LENDER: ['role_lender', 'role_lender_about'],
  TESTER: ['role_tester', 'role_tester_about'],
}
const TAB_KEY: Record<Tab, string> = { SHIFT: 'tab_shift', EARNINGS: 'tab_earnings', PASSPORT: 'tab_passport', ASK: 'tab_ask', VERIFY: 'tab_verify', SETTINGS: 'tab_settings' }
const WORK_KEY = (w: string) => [`work_${w}`, `work_${w}_about`] as const
// Listed so scripts/strings.mjs keeps them: the work profile keys are built above.
export const WORK_STRINGS = ['work_delivery', 'work_delivery_about', 'work_ride', 'work_ride_about', 'work_logistics', 'work_logistics_about', 'work_home', 'work_home_about', 'work_care', 'work_care_about', 'work_online', 'work_online_about']

// Measured on a Moto g32 (Snapdragon 680, Android 13), 20 Dec 2026: the site's proof table, from ml/REPORT.md.
const HUD: string[] = [
  'Classifier (heuristic): median 14 µs, p95 133 µs',
  'Passport (TEE): median 286 ms of 5',
  'Verify .saakshi: 52 ms, 1 run',
  'App CPU during replay: median 3–4 %',
  'Battery 30.0 → 33.0 °C · thermal status 0',
]

/* ---------- Onboarding (Onboarding.kt) ---------- */

const ASK: Partial<Record<Step, [string, string, string]>> = {
  LOCATION: ['onboarding_location_title', 'onboarding_location_why', 'onboarding_location_allow'],
  NOTIFY: ['onboarding_notify_title', 'onboarding_notify_why', 'onboarding_notify_allow'],
  ACCESS: ['onboarding_access_title', 'onboarding_access_why', 'onboarding_access_allow'],
  MIC: ['onboarding_mic_title', 'onboarding_mic_why', 'onboarding_mic_allow'],
}

function Onboarding({ s, d, t }: { s: State; d: Dispatch<Action>; t: T }) {
  const all = steps(s.role)
  const step = s.step!
  const next = () => d({ type: 'next' })
  const ask = ASK[step]
  const [keep, setKeep] = useState(false)
  return (
    <div className="mk-col mk-onboard">
      <p className="mk-muted">{t.t('onboarding_progress', all.indexOf(step) + 1, all.length)}</p>
      {step === 'LANGUAGE' && (
        <>
          <h2>{t.t('onboarding_language_title')}</h2>
          {LANGS.map(([l, k]) => (
            <Choice key={l} name="mk-lang" on={s.lang === l} onPick={() => d({ type: 'lang', lang: l })} title={t.t(k)} />
          ))}
          <button className="mk-cta mk-big" onClick={next}>{t.t('onboarding_next')}</button>
        </>
      )}
      {step === 'ROLE' && (
        <>
          <h2>{t.t('onboarding_role_title')}</h2>
          <p>{t.t('onboarding_role_why')}</p>
          {ROLES.map((r) => (
            <Choice key={r} name="mk-role" on={s.role === r} onPick={() => d({ type: 'role', role: r })} title={t.t(ROLE_KEY[r][0])} about={t.t(ROLE_KEY[r][1])} />
          ))}
          <button className="mk-cta mk-big" onClick={next} disabled={!s.role}>{t.t('onboarding_next')}</button>
        </>
      )}
      {step === 'WORK' && (
        <>
          <h2>{t.t('work_title')}</h2>
          <p>{t.t('work_why')}</p>
          <Works s={s} d={d} t={t} />
          <button className="mk-cta mk-big" onClick={next}>{t.t('onboarding_next')}</button>
        </>
      )}
      {ask && (
        <>
          <h2>{t.t(ask[0])}</h2>
          <p>{t.t(ask[1])}</p>
          <p className="mk-mocknote">MOCK MODE: no permission is asked; the button only marks it allowed.</p>
          {s.allowed.includes(step) ? (
            <>
              <p className="mk-good">
                <strong>{t.t('onboarding_allowed')}</strong>
              </p>
              <button className="mk-cta mk-big" onClick={next}>{t.t('onboarding_next')}</button>
            </>
          ) : (
            <>
              <button className="mk-cta mk-big" onClick={() => d({ type: 'allow', step })}>{t.t(ask[2])}</button>
              {step === 'ACCESS' && <p>{t.t('onboarding_access_steps')}</p>}
              <button className="mk-link" onClick={next}>{t.t('onboarding_skip')}</button>
            </>
          )}
        </>
      )}
      {step === 'KEEP' && (
        <>
          <h2>{t.t('onboarding_keep_title')}</h2>
          <p>{t.t('onboarding_keep_why')}</p>
          <button className="mk-ghost mk-big" aria-expanded={keep} onClick={() => setKeep(!keep)}>{t.t('onboarding_keep_open')}</button>
          {keep && <p className="mk-small">{t.t('keep_intro')}</p>}
          <button className="mk-cta mk-big" onClick={next}>{t.t('onboarding_finish')}</button>
        </>
      )}
    </div>
  )
}

function Works({ s, d, t }: { s: State; d: Dispatch<Action>; t: T }) {
  return (
    <div className="mk-col mk-tight">
      {WORKS.map((w) => {
        const [k, about] = WORK_KEY(w)
        return <Choice key={w} name="mk-work" on={s.work === w} onPick={() => d({ type: 'work', work: w })} title={t.t(k)} about={t.t(about)} />
      })}
    </div>
  )
}

/* ---------- Settings and Payout Sim ---------- */

function Settings({ s, d, t, now }: P) {
  const [confirm, setConfirm] = useState(false)
  const [switching, setSwitching] = useState<Role | 'pick' | null>(null)
  const tester = s.role === 'TESTER'
  const busy = s.replayAt !== null || s.shiftSince !== null
  const pct = s.replayAt === null ? 0 : Math.min(100, Math.floor(((now - s.replayAt) * SPEED * 100) / RIDE_MS))
  return (
    <div className="mk-col">
      <h3>{t.t('role_section')}</h3>
      <p>{t.t('role_current', t.t(ROLE_KEY[s.role!][0]))}</p>
      {switching === null && <button className="mk-ghost" onClick={() => setSwitching('pick')}>{t.t('role_switch')}</button>}
      {switching === 'pick' && (
        <Frame>
          <strong>{t.t('role_pick')}</strong>
          {ROLES.filter((r) => r !== s.role).map((r) => (
            <button key={r} className="mk-ghost mk-left" onClick={() => setSwitching(r)}>{t.t(ROLE_KEY[r][0])}</button>
          ))}
          <button className="mk-link" onClick={() => setSwitching(null)}>{t.t('role_cancel')}</button>
        </Frame>
      )}
      {switching && switching !== 'pick' && (
        <Frame>
          <strong>{t.t('role_confirm')}</strong>
          <p className="mk-mocknote">MOCK MODE: the app asks for the phone’s screen lock here.</p>
          <button
            className="mk-cta"
            onClick={() => {
              d({ type: 'role', role: switching })
              setSwitching(null)
            }}
          >
            {t.t('earnings_confirm')}
          </button>
          <button className="mk-link" onClick={() => setSwitching(null)}>{t.t('role_cancel')}</button>
        </Frame>
      )}

      <h3>{t.t('settings_language')}</h3>
      {LANGS.map(([l, k]) => (
        <Choice key={l} name="mk-set-lang" on={s.lang === l} onPick={() => d({ type: 'lang', lang: l })} title={t.t(k)} />
      ))}

      {tester && (
        <>
          <h3>{t.t('settings_demo')}</h3>
          <p className="mk-small">{t.t('settings_demo_note')}</p>
          <button className="mk-ghost" disabled={s.replayAt !== null} onClick={() => d({ type: 'replay', at: Date.now() })}>
            {s.replayAt !== null ? t.t('settings_replay_progress', pct) : t.t('settings_replay')}
          </button>
          <button className="mk-ghost" onClick={() => d({ type: 'history', now: Date.now(), text: t.t('settings_history_done') })}>{t.t('settings_history')}</button>
          <button className="mk-ghost" onClick={() => d({ type: 'sim', open: true })}>{t.t('sim_title')}</button>
        </>
      )}

      {s.role !== 'LENDER' && (
        <>
          <h3>{t.t('work_title')}</h3>
          <Works s={s} d={d} t={t} />
          <p className="mk-small">{t.t('work_note')}</p>
        </>
      )}

      {tester && <Toggle on={s.hud} onChange={(on) => d({ type: 'hud', on })} label={t.t('settings_hud')} />}

      <button className="mk-ghost mk-danger" onClick={() => (busy ? d({ type: 'toast', text: t.t('settings_delete_busy') }) : setConfirm(true))}>
        {t.t('settings_delete')}
      </button>
      {confirm && (
        <div className="mk-dialog" role="alertdialog" aria-modal="false" aria-labelledby="mk-del">
          <p id="mk-del">{t.t('settings_delete_confirm')}</p>
          <div className="mk-actions">
            <button className="mk-link" onClick={() => setConfirm(false)}>{t.t('settings_cancel')}</button>
            <button
              className="mk-link mk-bad"
              onClick={() => {
                setConfirm(false)
                d({ type: 'wipe', text: t.t('settings_deleted') })
              }}
            >
              {t.t('settings_delete_yes')}
            </button>
          </div>
        </div>
      )}
    </div>
  )
}

function Sim({ s, d, t }: P) {
  const [sent, setSent] = useState(false)
  return (
    <div className="mk-col">
      <button className="mk-link mk-left" onClick={() => d({ type: 'sim', open: false })}>← {t.t('sim_back')}</button>
      <h2>{t.t('sim_title')}</h2>
      <p>{t.t('sim_intro')}</p>
      <button
        className="mk-cta mk-big"
        onClick={() => {
          d({ type: 'payout', now: Date.now(), text: `QuickBite Partner. Payout credited. ${N01}` })
          setSent(true)
        }}
      >
        {t.t('sim_send_sample')}
      </button>
      {sent && <p className="mk-good">{t.t('sim_sent')}</p>}
      <button className="mk-ghost mk-big" onClick={() => d({ type: 'bank', text: t.t(s.bank ? 'bank_duplicate' : 'bank_saved') })}>{t.t('sim_send_bank')}</button>
      <p className="mk-small">{t.t('sim_bank_why')}</p>
    </div>
  )
}

// samples/notifications.json n01, posted by the Sim under the fictional QuickBite Partner app.
const N01 = '₹1,240.50 has been credited to your bank account for 14-20 Dec.'

/* ---------- Shell ---------- */

export default function MockApp({ onProgress }: { onProgress?: (p: Progress) => void }) {
  const [s, d] = useReducer(reduce, initial)
  const [now, setNow] = useState(Date.now)
  const [heads, setHeads] = useState(false)
  const t = useMemo(() => make(s.lang), [s.lang])
  const body = useRef<HTMLDivElement>(null)
  const nav = useRef<HTMLElement>(null)

  // The clock ticks each second, and 4× a second while a replay runs.
  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), s.replayAt !== null ? 250 : 1000)
    return () => clearInterval(id)
  }, [s.replayAt])

  useEffect(() => {
    if (s.replayAt !== null && (now - s.replayAt) * SPEED >= RIDE_MS) d({ type: 'replayed', at: now })
  }, [now, s.replayAt])

  useEffect(() => {
    if (!s.heads) return
    setHeads(true)
    const id = setTimeout(() => setHeads(false), 5000)
    return () => clearTimeout(id)
  }, [s.heads])

  useEffect(() => {
    if (!s.toast) return
    const id = setTimeout(() => d({ type: 'toast', text: '' }), 4000)
    return () => clearTimeout(id)
  }, [s.toast, s.said])

  useEffect(() => {
    body.current?.scrollTo({ top: 0 })
  }, [s.tab, s.sim, s.step])

  const done = s.step === null

  // A step, verdict or screen that replaces the focused button would drop keyboard focus to the page top: move it to the new screen.
  const last = useRef<Element | null>(null)
  useLayoutEffect(() => {
    if (!last.current || last.current.isConnected || (document.activeElement && document.activeElement !== document.body)) return
    last.current = null
    const to = body.current?.querySelector<HTMLElement>('.mk-banner, h2') ?? body.current
    if (!to) return
    to.tabIndex = -1
    to.focus({ preventScroll: true })
  })

  // Root.kt: one label size for every tab, the largest (11 down to 7) at which the longest label still fits.
  useLayoutEffect(() => {
    const el = nav.current
    if (!el) return
    const spans = [...el.querySelectorAll('span')]
    // Measured in bold (the selected tab's weight) with the text's true width: scrollWidth rounds and misses a sub-pixel overflow.
    const range = document.createRange()
    const over = (x: HTMLElement) => (range.selectNodeContents(x), range.getBoundingClientRect().width > x.getBoundingClientRect().width + 0.01)
    const fit = () => {
      let px = 11
      el.classList.add('mk-measure')
      el.style.fontSize = `${px}px`
      while (px > 7 && spans.some(over)) el.style.fontSize = `${(px -= 0.5)}px`
      el.classList.remove('mk-measure')
    }
    fit()
    // Again when the screen gets narrower or wider (a phone turned, a window resized); only width matters.
    let w = el.clientWidth
    const ro = new ResizeObserver(() => el.clientWidth !== w && ((w = el.clientWidth), fit()))
    ro.observe(el)
    return () => ro.disconnect()
  }, [s.lang, s.role, done])

  useEffect(() => {
    onProgress?.({
      setup: done,
      role: done ? s.role : null,
      payout: s.payouts.some((p) => p.source === 'sim' && !p.pending),
      bank: bankMatched(s) !== null,
      ride: s.ride.length > 0,
      passport: s.passport !== null,
      warn: s.seen.warn,
      invalid: s.seen.invalid,
      lang: s.seen.lang,
    })
  }, [s, done, onProgress])

  const role = s.role ?? 'RIDER'
  const tabs = TABS[role]
  const p: P = { s, d, t, now }
  const title = done ? (s.sim ? t.t('sim_title') : t.t(TAB_KEY[s.tab])) : ''
  const sans = s.lang !== 'en'

  return (
    <div className={`mk-app${sans ? ' mk-sans' : ''}`} lang={s.lang} onFocus={(e) => (last.current = e.target)}>
      <div className="mk-status" aria-hidden="true">
        <span>{clock(now)}</span>
        <span>✈ ▮</span>
      </div>
      <div className="mk-mockbar">MOCK MODE · DEMO DATA</div>
      {s.role === 'TESTER' && done && <div className="mk-testbar">{t.t('ui_demo_build')}</div>}
      {done && (
        <header className="mk-head">
          <span className="mk-brand">{t.t('app_name')}</span>
          <span className="mk-pipe" aria-hidden="true">|</span>
          <h2 className="mk-title">{title}</h2>
          <span className="mk-muted">{t.t(ROLE_KEY[role][0])}</span>
        </header>
      )}
      {done && s.hud && s.role === 'TESTER' && (
        <div className="mk-hud" aria-label="Performance HUD">
          <strong>Moto g32, 20 Dec 2026 (measured, not live)</strong>
          {HUD.map((l) => (
            <span key={l}>{l}</span>
          ))}
        </div>
      )}
      <div className="mk-body" ref={body}>
        {!done ? (
          <Onboarding s={s} d={d} t={t} />
        ) : s.sim ? (
          <Sim {...p} />
        ) : s.tab === 'SHIFT' ? (
          <Shift {...p} />
        ) : s.tab === 'EARNINGS' ? (
          <Earnings {...p} />
        ) : s.tab === 'PASSPORT' ? (
          <Passport {...p} />
        ) : s.tab === 'ASK' ? (
          <Ask {...p} />
        ) : s.tab === 'VERIFY' ? (
          <Check {...p} />
        ) : (
          <Settings {...p} />
        )}
      </div>
      {done && (
        <nav className="mk-tabs" aria-label="App tabs" ref={nav}>
          {tabs.map((x) => (
            <button key={x} className={x === s.tab ? 'mk-on' : ''} aria-current={x === s.tab ? 'page' : undefined} onClick={() => d({ type: 'tab', tab: x })}>
              <Icon tab={x} />
              <span>{t.t(TAB_KEY[x])}</span>
            </button>
          ))}
        </nav>
      )}
      <div className="mk-gesture" aria-hidden="true" />
      {heads && (
        <button className="mk-heads" onClick={() => (setHeads(false), d({ type: 'tab', tab: 'EARNINGS' }))}>
          <span className="mk-small">QuickBite Partner · {clock(now)}</span>
          <strong>Payout credited</strong>
          <span>{N01}</span>
        </button>
      )}
      {s.toast && (
        <div key={s.said} className="mk-toast">
          {s.toast}
        </div>
      )}
      {/* A new node per announcement: a repeated text (a second bank SMS, say) is read again. */}
      <div className="sr" aria-live="polite">
        <span key={s.said}>{s.announce}</span>
      </div>
    </div>
  )
}
