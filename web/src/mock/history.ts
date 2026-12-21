// The app's "Load sample history" (shared/.../replay/History.kt), ported so the mock shows the same DEMO weeks.
// Kotlin's seeded Random is XorWow; it is ported bit for bit so each day matches the app for the same date.

const MIN = 60_000
const DAY = 86_400_000
const IST = 330 * MIN
const WEEKS = 13

class XorWow {
  private x: number
  private y: number
  private z = 0
  private w = 0
  private v: number
  private addend: number
  // kotlin.random.Random(seed: Long)
  constructor(seed: number) {
    const s1 = seed | 0
    const s2 = Math.floor(seed / 2 ** 32) | 0
    this.x = s1
    this.y = s2
    this.v = ~s1
    this.addend = (s1 << 10) ^ (s2 >>> 4)
    for (let i = 0; i < 64; i++) this.next()
  }
  next(): number {
    let t = this.x
    t ^= t >>> 2
    this.x = this.y
    this.y = this.z
    this.z = this.w
    const v0 = this.v
    this.w = v0
    t = t ^ (t << 1) ^ v0 ^ (v0 << 4)
    this.v = t
    this.addend = (this.addend + 362437) | 0
    return (t + this.addend) | 0
  }
  int(until: number): number {
    if ((until & -until) === until) {
      const bits = 31 - Math.clz32(until)
      return bits === 0 ? 0 : this.next() >>> (32 - bits)
    }
    for (;;) {
      const bits = this.next() >>> 1
      const v = bits % until
      if (bits - v + (until - 1) <= 0x7fffffff) return v
    }
  }
}

export type Kind = 'RIDING' | 'DROP_OFF' | 'WAITING'
export type Seg = { start: number; end: number; kind: Kind }
export type Pay = { time: number; paise: number; kind: 'PAYOUT' | 'INCENTIVE' | 'TIP' }

// Epoch day of an IST date and back; IST has no DST.
const epochDay = (ms: number) => Math.floor((ms + IST) / DAY)
const startOf = (day: number) => day * DAY - IST
// ISO day of week: 1 = Monday … 7 = Sunday (1970-01-01 was a Thursday).
const isoDow = (day: number) => ((((day + 3) % 7) + 7) % 7) + 1
const mondayOf = (day: number) => day - isoDow(day) + 1

export function generate(now: number): { segments: Seg[]; payouts: Pay[]; first: number } {
  const last = epochDay(now) - 1
  const first = mondayOf(last) - (WEEKS - 1) * 7
  const segments: Seg[] = []
  const payouts: Pay[] = []
  for (let day = first; day <= last; day++) {
    // Never Monday, so the week of yesterday always has data.
    const off = 2 + new XorWow(mondayOf(day)).int(6)
    if (isoDow(day) !== off) workDay(day, segments, payouts)
  }
  return { segments, payouts, first }
}

function workDay(day: number, segments: Seg[], payouts: Pay[]) {
  const rnd = new XorWow(day)
  let t = startOf(day) + (10 * 60 + rnd.int(45)) * MIN
  const add = (kind: Kind, minutes: number) => {
    segments.push({ start: t, end: t + minutes * MIN, kind })
    t += minutes * MIN
  }
  const orders = 16 + rnd.int(5)
  let earned = 0
  for (let i = 0; i < orders; i++) {
    add('RIDING', 12 + rnd.int(10))
    add('DROP_OFF', 2 + rnd.int(4))
    if (i < orders - 1) add('WAITING', 4 + rnd.int(9))
    earned += (38 + rnd.int(19)) * 100
  }
  payouts.push({ time: t + 5 * MIN, paise: earned, kind: 'PAYOUT' })
  if (rnd.int(2) === 0) payouts.push({ time: t + 6 * MIN, paise: 10_000, kind: 'INCENTIVE' })
  if (rnd.int(3) === 0) payouts.push({ time: t + 7 * MIN, paise: (20 + rnd.int(31)) * 100, kind: 'TIP' })
}

/** Paise per IST week (Monday start), oldest first, with each week's Monday as an epoch day. */
export function weekly(now: number): { monday: number; paise: number }[] {
  const { payouts, first } = generate(now)
  const weeks = Array.from({ length: WEEKS }, (_, i) => ({ monday: first + i * 7, paise: 0 }))
  for (const p of payouts) weeks[Math.floor((epochDay(p.time) - first) / 7)].paise += p.paise
  return weeks
}

export const isoDate = (day: number) => new Date(day * DAY).toISOString().slice(0, 10)
export const testing = { XorWow }
