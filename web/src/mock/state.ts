// The mock app's state: one reducer, nothing persisted, nothing sent anywhere.
import type { Lang } from './i18n.ts'
import { generate, type Kind } from './history.ts'
import type { Verdict } from '../core.ts'

export type Role = 'RIDER' | 'LENDER' | 'TESTER'
export type Work = 'delivery' | 'ride' | 'logistics' | 'home' | 'care' | 'online'
export type Tab = 'SHIFT' | 'EARNINGS' | 'PASSPORT' | 'ASK' | 'VERIFY' | 'SETTINGS'
export type Step = 'LANGUAGE' | 'ROLE' | 'WORK' | 'LOCATION' | 'NOTIFY' | 'ACCESS' | 'MIC' | 'KEEP'

export type Seg = { start: number; end: number; kind: Kind }
export type Payout = { id: number; time: number; paise: number; kind: 'PAYOUT' | 'INCENTIVE' | 'TIP'; source: 'sim' | 'history'; pending: boolean }
export type Passport = { qr: string; file: string; payload: any; url: string; ms: number; validDays: number; band: boolean }
export type Checked = { verdict: Verdict; ms: number; file: boolean } | { error: true }

export const WORKS: Work[] = ['delivery', 'ride', 'logistics', 'home', 'care', 'online']
export const ROLES: Role[] = ['RIDER', 'LENDER', 'TESTER']
const ALL_STEPS: Step[] = ['LANGUAGE', 'ROLE', 'WORK', 'LOCATION', 'NOTIFY', 'ACCESS', 'MIC', 'KEEP']

// Steps.kt: a Lender sees only language and role (Android 13+, so NOTIFY is shown).
export const steps = (role: Role | null): Step[] => ALL_STEPS.filter((s) => s === 'LANGUAGE' || s === 'ROLE' || role !== 'LENDER')

export const TABS: Record<Role, Tab[]> = {
  RIDER: ['SHIFT', 'EARNINGS', 'PASSPORT', 'ASK', 'SETTINGS'],
  LENDER: ['VERIFY', 'SETTINGS'],
  TESTER: ['SHIFT', 'EARNINGS', 'PASSPORT', 'ASK', 'VERIFY', 'SETTINGS'],
}

// The sample ride (ml/data/sample/demo-ride.csv): 4 min moving, 2 walking, 3 still, 3 moving; replayed at 20×.
export const RIDE: [Kind, number][] = [['RIDING', 4], ['DROP_OFF', 2], ['WAITING', 3], ['RIDING', 3]]
export const RIDE_MS = 12 * 60_000
export const SPEED = 20

export type State = {
  lang: Lang
  step: Step | null
  role: Role | null
  work: Work
  allowed: Step[]
  tab: Tab
  sim: boolean
  shiftSince: number | null
  replayAt: number | null
  ride: Seg[]
  history: Seg[]
  payouts: Payout[]
  nextId: number
  bank: boolean
  validDays: 7 | 30 | 90
  band: boolean
  hud: boolean
  passport: Passport | null
  checked: Checked | null
  heads: number
  toast: string
  announce: string
  // Bumped with every announcement, so the live region re-announces a repeated text.
  said: number
  // Outside progress only: what the visitor has seen so far.
  seen: { warn: boolean; invalid: boolean; lang: boolean }
}

export const initial: State = {
  lang: 'en',
  step: 'LANGUAGE',
  role: null,
  work: 'delivery',
  allowed: [],
  tab: 'SHIFT',
  sim: false,
  shiftSince: null,
  replayAt: null,
  ride: [],
  history: [],
  payouts: [],
  nextId: 1,
  bank: false,
  validDays: 30,
  band: false,
  hud: false,
  passport: null,
  checked: null,
  heads: 0,
  toast: '',
  announce: '',
  said: 0,
  seen: { warn: false, invalid: false, lang: false },
}

export type Action =
  | { type: 'lang'; lang: Lang }
  | { type: 'role'; role: Role }
  | { type: 'work'; work: Work }
  | { type: 'allow'; step: Step }
  | { type: 'next' }
  | { type: 'tab'; tab: Tab }
  | { type: 'sim'; open: boolean }
  | { type: 'shift'; at: number | null }
  | { type: 'replay'; at: number }
  | { type: 'replayed'; at: number }
  | { type: 'history'; now: number; text: string }
  | { type: 'payout'; now: number; text: string }
  | { type: 'settle'; id: number; ok: boolean }
  | { type: 'bank'; text: string }
  | { type: 'validDays'; days: 7 | 30 | 90 }
  | { type: 'band'; on: boolean }
  | { type: 'hud'; on: boolean }
  | { type: 'passport'; passport: Passport | null }
  | { type: 'checked'; checked: Checked | null; say?: string }
  | { type: 'toast'; text: string }
  | { type: 'say'; text: string }
  | { type: 'wipe'; text: string }

const say = (s: State, text: string) => ({ announce: text, said: s.said + 1 })

export function reduce(s: State, a: Action): State {
  switch (a.type) {
    case 'lang':
      return { ...s, lang: a.lang, seen: { ...s.seen, lang: s.seen.lang || a.lang !== 'en' } }
    case 'role':
      return s.step ? { ...s, role: a.role } : { ...s, role: a.role, tab: TABS[a.role][0], sim: false }
    case 'work':
      return { ...s, work: a.work }
    case 'allow':
      return { ...s, allowed: [...s.allowed, a.step] }
    case 'next': {
      const all = steps(s.role)
      const next = all[all.indexOf(s.step!) + 1] ?? null
      return next ? { ...s, step: next } : { ...s, step: null, role: s.role ?? 'RIDER', tab: TABS[s.role ?? 'RIDER'][0] }
    }
    case 'tab':
      return { ...s, tab: a.tab, sim: false }
    case 'sim':
      return { ...s, sim: a.open }
    case 'shift':
      return { ...s, shiftSince: a.at }
    case 'replay':
      return { ...s, replayAt: a.at, ride: [] }
    case 'replayed': {
      // Replay.kt shifts the ride so it ends when the replay started.
      let t = s.replayAt! - RIDE_MS
      const ride = RIDE.map(([kind, min]) => ({ kind, start: t, end: (t += min * 60_000) }))
      return { ...s, replayAt: null, ride }
    }
    case 'history': {
      if (s.history.length) return { ...s, toast: a.text, ...say(s, a.text) }
      const g = generate(a.now)
      let id = s.nextId
      const rows: Payout[] = g.payouts.map((p) => ({ ...p, id: id++, source: 'history', pending: false }))
      return { ...s, history: g.segments, payouts: [...rows, ...s.payouts], nextId: id, toast: a.text, ...say(s, a.text) }
    }
    case 'payout':
      return {
        ...s,
        payouts: [...s.payouts, { id: s.nextId, time: a.now, paise: 124050, kind: 'PAYOUT', source: 'sim', pending: true }],
        nextId: s.nextId + 1,
        heads: s.heads + 1,
        ...say(s, a.text),
      }
    case 'settle':
      return { ...s, payouts: s.payouts.flatMap((p) => (p.id !== a.id ? [p] : a.ok ? [{ ...p, pending: false }] : [])) }
    case 'bank':
      return { ...s, bank: true, toast: a.text, ...say(s, a.text) }
    case 'validDays':
      return { ...s, validDays: a.days }
    case 'band':
      return { ...s, band: a.on }
    case 'hud':
      return { ...s, hud: a.on }
    case 'passport':
      return { ...s, passport: a.passport }
    case 'checked': {
      const v = a.checked && 'verdict' in a.checked ? a.checked.verdict : null
      return {
        ...s,
        checked: a.checked,
        ...(a.say ? say(s, a.say) : {}),
        seen: {
          ...s.seen,
          warn: s.seen.warn || (v?.status === 'SIGNATURE_OK_KEY_NOT_VERIFIED' && v.demo),
          invalid: s.seen.invalid || v?.status === 'INVALID',
        },
      }
    }
    case 'toast':
      return { ...s, toast: a.text, ...(a.text ? say(s, a.text) : {}) }
    case 'say':
      return { ...s, ...say(s, a.text) }
    case 'wipe':
      // Settings → Delete my data: every shift, earning and passport goes; language, role and kind of work stay.
      return { ...initial, lang: s.lang, step: null, role: s.role, work: s.work, allowed: s.allowed, tab: s.tab, seen: s.seen, toast: a.text, ...say(s, a.text) }
  }
}

/** Confirmed sim payouts with no shift segment in the 12 h before them (Anomalies PAYOUT_WITHOUT_SHIFT). */
export function noShift(s: State): Payout[] {
  if (s.work === 'online') return []
  const segs = [...s.ride, ...s.history]
  const H12 = 12 * 3_600_000
  return s.payouts.filter((p) => !p.pending && p.source === 'sim' && !segs.some((g) => g.end > p.time - H12 && g.start <= p.time))
}
