import strings from './strings.json'

export type Lang = 'en' | 'ta' | 'hi'
type Entry = string | Record<string, string>
const S = strings as Record<Lang, Record<string, Entry>>

// Android format args: %1$d, %2$s, %d, %s and %%.
function fmt(s: string, args: (string | number)[]): string {
  let i = 0
  return s.replace(/%(?:(\d+)\$)?([ds%])/g, (_, n, c) => (c === '%' ? '%' : String(args[n ? Number(n) - 1 : i++] ?? '')))
}

export function make(lang: Lang) {
  const get = (key: string): Entry => S[lang][key] ?? S.en[key] ?? key
  const t = (key: string, ...args: (string | number)[]) => {
    const e = get(key)
    return fmt(typeof e === 'string' ? e : e.other, args)
  }
  const rules = new Intl.PluralRules(lang)
  const p = (key: string, n: number, ...args: (string | number)[]) => {
    const e = get(key)
    const s = typeof e === 'string' ? e : (e[rules.select(n)] ?? e.other)
    return fmt(s, args.length ? args : [n])
  }
  return { t, p, lang }
}

export type T = ReturnType<typeof make>

// Display only: paise stay integers, formatted like the app's Money.kt (Indian grouping, no ".00").
export function rupees(paise: number): string {
  const a = Math.abs(paise)
  const f = a % 100
  return `${paise < 0 ? '-' : ''}₹${Math.floor(a / 100).toLocaleString('en-IN')}${f ? '.' + String(f).padStart(2, '0') : ''}`
}

const IST = 330 * 60_000
const iso = (ms: number) => new Date(ms + IST).toISOString()
export const clock = (ms: number) => iso(ms).slice(11, 16)
export const dayMonth = (ms: number, lang: Lang) =>
  new Intl.DateTimeFormat(`${lang}-IN`, { day: 'numeric', month: 'short', timeZone: 'Asia/Kolkata' }).format(ms)
export const ymd = (ms: number) => iso(ms).slice(0, 10)
