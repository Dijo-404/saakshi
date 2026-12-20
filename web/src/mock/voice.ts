// The Ask tab's typed questions: shared/voice/Intents.kt (keyword match) and rider/voice/Answers.kt (sums from the ledger).
import rules from './intents.json' with { type: 'json' }
import type { Lang } from './i18n.ts'

export type Intent = 'EARNINGS_TODAY' | 'EARNINGS_WEEK' | 'EARNINGS_MONTH' | 'HOURS_WEEK' | 'PASSPORT_STATUS'
export type Answer =
  | { kind: 'earned'; intent: Intent; paise: number; demo: boolean }
  | { kind: 'worked'; minutes: number; demo: boolean }
  | { kind: 'passport'; ready: boolean }

const norm = (s: string) => s.normalize('NFKC').toLowerCase()
const R = rules as Record<Lang, Record<Intent, string[][]>>

// Intents in the file's order (priority); each keyword group must hit.
export function match(text: string, lang: Lang): Intent | null {
  const input = norm(text)
  const hit = Object.entries(R[lang] ?? {}).find(([, groups]) => groups.every((g) => g.some((k) => input.includes(norm(k)))))
  return hit ? (hit[0] as Intent) : null
}

const DAY = 86_400_000
const IST = 330 * 60_000

type Inputs = { segments: { start: number; end: number }[]; payouts: { time: number; paise: number }[] }

// Every row in mock mode is sample data, so any row in range makes the answer DEMO, as in the app.
export function answer(intent: Intent, inp: Inputs, now: number): Answer {
  if (intent === 'PASSPORT_STATUS') return { kind: 'passport', ready: inp.segments.length > 0 }
  const day = Math.floor((now + IST) / DAY)
  const date = new Date(day * DAY)
  const from =
    intent === 'EARNINGS_TODAY' ? day : intent === 'EARNINGS_MONTH' ? day - date.getUTCDate() + 1 : day - ((((day + 3) % 7) + 7) % 7)
  const start = from * DAY - IST
  if (intent === 'HOURS_WEEK') {
    const active = inp.segments.filter((g) => g.end > start && g.start < now)
    const ms = active.reduce((n, g) => n + Math.max(0, Math.min(g.end, now) - Math.max(g.start, start)), 0)
    return { kind: 'worked', minutes: Math.floor(ms / 60_000), demo: active.length > 0 }
  }
  const rows = inp.payouts.filter((p) => p.time >= start && p.time <= now)
  return { kind: 'earned', intent, paise: rows.reduce((n, p) => n + p.paise, 0), demo: rows.length > 0 }
}
