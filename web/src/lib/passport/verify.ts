// Verdict logic of shared/passport/Verifier.kt (docs/passport.md §5), minus the attestation chain check.
import { encode, type Json } from './canonical.ts';
import { b64dec, read, subjectOf, verifySig, type Envelope } from './codec.ts';

export type Status = 'VALID' | 'SIGNATURE_OK_KEY_NOT_VERIFIED' | 'INVALID' | 'EXPIRED';

/** Codes match Verifier.kt's Reason, plus CHAIN_NOT_CHECKED: the browser does not check X.509 attestation. */
export type Reason = '' | 'UNREADABLE' | 'UNSUPPORTED' | 'TAMPERED' | 'SUBJECT' | 'FUTURE' | 'NOT_ATTESTED' | 'CHAIN_NOT_CHECKED';

export type Bounds = { min?: number; max?: number };

export type Summary = {
  id: string;
  v: number;
  issuedAt: number;
  expiresAt?: number;
  periodFrom: string;
  periodTo: string;
  disclosure: 'FULL' | 'BAND';
  weeks: number;
  weeklyIncomeMedianPaise?: number;
  incomeBandPaise?: Bounds;
  earningsPerActiveHourPaise?: number;
  weeklyActiveMinMedian: number;
  daysWorkedTotal: number;
  cvPermille: number;
  stabilityBand: string;
  unwitnessedWeeks: number;
  fuelPaisePerKm?: number;
  weeklyDistanceMedianM?: number;
  weeklyFuelMedianPaise?: number;
  weeklyNetMedianPaise?: number;
  netBandPaise?: Bounds;
  restoredWeeks: number;
  mockFixes: number;
  teleports: number;
  motionMismatchMin: number;
  app: { pkg: string; ver: string };
};

export type Verdict = {
  status: Status;
  reason: Reason;
  /** One English sentence for the reason; the site may show its own text instead. */
  message: string;
  demo: boolean;
  /** v1 only: issued more than 30 days before the check. */
  stale: boolean;
  subject?: string;
  /** The parsed payload, present once it has a supported shape (also for INVALID tampered, as in the app). */
  payload?: any;
  /** Figures to show; absent for INVALID, since they could be forged. */
  summary?: Summary;
};

export const DAY_MS = 86_400_000;
const SKEW_MS = DAY_MS;
const IST_MS = 330 * 60_000;
const STALE_MS = 30 * DAY_MS;
const VALIDITY_DAYS = [7, 30, 90];
const MAX_FUEL = 10_000;
const EDGES = [2_000, 3_000, 4_000, 5_000, 6_000, 8_000, 10_000, 15_000].map((r) => r * 100);
const BANDS: Bounds[] = [undefined, ...EDGES].map((min, i) => ({ ...(min === undefined ? {} : { min }), ...(i < EDGES.length ? { max: EDGES[i] } : {}) }));

const MESSAGES: Record<Reason, string> = {
  '': '',
  UNREADABLE: 'This is not a Saakshi passport.',
  UNSUPPORTED: 'The passport has fields or values this version does not accept.',
  TAMPERED: 'The signature does not match: the passport was changed or signed with another key.',
  SUBJECT: 'The passport subject does not match its key.',
  FUTURE: 'The passport says it was issued after today.',
  NOT_ATTESTED: 'Signature OK, but the key is not verified: no attested key the browser can trust. Check the full .saakshi file in the Saakshi app.',
  CHAIN_NOT_CHECKED: 'Signature OK. Hardware-key attestation is checked in the Saakshi app, not in the browser.',
};

// Field types of Payload.kt and the scoring types it holds; '?' marks an optional field.
type Type = 'int' | 'long' | 'string' | 'bool' | string[] | { [field: string]: Type };
const BOUNDS = { 'min?': 'long', 'max?': 'long' } as const;
const PAYLOAD: { [field: string]: Type } = {
  v: 'int',
  id: 'string',
  subject: 'string',
  issuedAt: 'long',
  period: { from: 'string', to: 'string' },
  summary: {
    weeksCovered: 'int',
    'weeklyIncomeMedianPaise?': 'long',
    weeklyActiveMinMedian: 'int',
    daysWorkedTotal: 'int',
    'earningsPerActiveHourPaise?': 'long',
    cvPermille: 'int',
    stabilityBand: ['A', 'B', 'C', 'INSUFFICIENT'],
    unwitnessedWeeks: 'int',
    'weeklyIncomeBandPaise?': BOUNDS,
  },
  integrity: { mockFixes: 'int', teleports: 'int', motionMismatchMin: 'int' },
  demo: 'bool',
  app: { pkg: 'string', ver: 'string' },
  'expiresAt?': 'long',
  'disclosure?': ['FULL', 'BAND'],
  'expenses?': {
    fuelPaisePerKm: 'long',
    weeklyDistanceMedianM: 'long',
    weeklyFuelMedianPaise: 'long',
    'weeklyNetMedianPaise?': 'long',
    'weeklyNetBandPaise?': BOUNDS,
  },
  'restored?': { weeks: 'int', from: ['list', 'string'] },
};

const isObject = (v: Json | undefined): v is { [key: string]: Json } => typeof v === 'object' && v !== null && !Array.isArray(v);

function fits(value: Json, type: Type): boolean {
  if (type === 'int') return typeof value === 'number' && value >= -(2 ** 31) && value < 2 ** 31;
  if (type === 'long') return typeof value === 'number';
  if (type === 'string') return typeof value === 'string';
  if (type === 'bool') return typeof value === 'boolean';
  if (Array.isArray(type)) {
    if (type[0] === 'list') return Array.isArray(value) && value.every((x) => typeof x === 'string');
    return typeof value === 'string' && (type as string[]).includes(value);
  }
  if (!isObject(value)) return false;
  const fields = Object.keys(type);
  const names = fields.map((f) => f.replace(/\?$/, ''));
  if (!Object.keys(value).every((k) => names.includes(k))) return false;
  return fields.every((f, i) => (Object.hasOwn(value, names[i]) ? fits(value[names[i]], type[f]) : f.endsWith('?')));
}

const sameBounds = (a: Bounds | undefined, b: Bounds) => a !== undefined && a.min === b.min && a.max === b.max && Object.keys(a).length === Object.keys(b).length;
const inTable = (b: Bounds | undefined) => BANDS.some((t) => sameBounds(b, t));

// Payload.wellFormed(): each version has one exact field set.
function wellFormed(p: any): boolean {
  const s = p.summary;
  const e = p.expenses;
  const exact = s.weeklyIncomeMedianPaise !== undefined && s.earningsPerActiveHourPaise !== undefined && s.weeklyIncomeBandPaise === undefined;
  if (p.v === 1) return exact && p.expiresAt === undefined && p.disclosure === undefined && e === undefined && p.restored === undefined;
  if (p.v !== 2) return false;
  if (p.expiresAt === undefined || !VALIDITY_DAYS.some((d) => p.expiresAt - p.issuedAt === d * DAY_MS)) return false;
  if (e !== undefined && !(e.fuelPaisePerKm >= 1 && e.fuelPaisePerKm <= MAX_FUEL)) return false;
  const r = p.restored;
  if (r !== undefined) {
    const sorted = [...new Set<string>(r.from)].sort();
    const ok = r.weeks >= 1 && r.weeks <= 13 && r.from.length >= 1 && r.from.length <= 4 && sorted.join() === r.from.join() && sorted.length === r.from.length;
    if (!ok || !r.from.every((x: string) => /^[A-Za-z0-9_-]{16}$/.test(x) && x !== p.subject)) return false;
  }
  if (p.disclosure === 'FULL') return exact && (e === undefined || (e.weeklyNetMedianPaise !== undefined && e.weeklyNetBandPaise === undefined));
  if (p.disclosure === 'BAND') {
    return (
      s.weeklyIncomeMedianPaise === undefined &&
      s.earningsPerActiveHourPaise === undefined &&
      inTable(s.weeklyIncomeBandPaise) &&
      (e === undefined || (e.weeklyNetMedianPaise === undefined && inTable(e.weeklyNetBandPaise)))
    );
  }
  return false;
}

function summarise(p: any): Summary {
  const { summary: s, expenses: e = {}, integrity: i } = p;
  const out: Summary = {
    id: p.id,
    v: p.v,
    issuedAt: p.issuedAt,
    expiresAt: p.expiresAt,
    periodFrom: p.period.from,
    periodTo: p.period.to,
    disclosure: p.disclosure ?? 'FULL',
    weeks: s.weeksCovered,
    weeklyIncomeMedianPaise: s.weeklyIncomeMedianPaise,
    incomeBandPaise: s.weeklyIncomeBandPaise,
    earningsPerActiveHourPaise: s.earningsPerActiveHourPaise,
    weeklyActiveMinMedian: s.weeklyActiveMinMedian,
    daysWorkedTotal: s.daysWorkedTotal,
    cvPermille: s.cvPermille,
    stabilityBand: s.stabilityBand,
    unwitnessedWeeks: s.unwitnessedWeeks,
    fuelPaisePerKm: e.fuelPaisePerKm,
    weeklyDistanceMedianM: e.weeklyDistanceMedianM,
    weeklyFuelMedianPaise: e.weeklyFuelMedianPaise,
    weeklyNetMedianPaise: e.weeklyNetMedianPaise,
    netBandPaise: e.weeklyNetBandPaise,
    restoredWeeks: p.restored?.weeks ?? 0,
    mockFixes: i.mockFixes,
    teleports: i.teleports,
    motionMismatchMin: i.motionMismatchMin,
    app: { pkg: p.app.pkg, ver: p.app.ver },
  };
  for (const k of Object.keys(out) as (keyof Summary)[]) if (out[k] === undefined) delete out[k];
  return out;
}

export type VerifyOptions = {
  /** Scan time, epoch ms; defaults to Date.now(). */
  now?: number;
  /** Subjects this viewer already proved with a full file (the app's trusted set). The browser has none by default. */
  known?: (subject: string) => boolean;
};

const verdict = (status: Status, reason: Reason, rest: Partial<Verdict> = {}): Verdict => ({
  status,
  reason,
  message: MESSAGES[reason],
  demo: false,
  stale: false,
  ...rest,
});

/** Verifies a QR string (SAAKSHI1.…) or .saakshi file text, in the order of Verifier.verify: INVALID beats EXPIRED. */
export async function verifyInput(text: string, opts: VerifyOptions = {}): Promise<Verdict> {
  const now = opts.now ?? Date.now();
  let envelope: Envelope;
  try {
    envelope = await read(text);
  } catch {
    return verdict('INVALID', 'UNREADABLE');
  }
  const p: any = envelope.p;
  if (!fits(p, PAYLOAD) || !wellFormed(p)) return verdict('INVALID', 'UNSUPPORTED');
  const base = { payload: p, subject: p.subject as string, demo: p.demo as boolean, stale: p.v === 1 && now - p.issuedAt > STALE_MS };
  let k: Uint8Array, sig: Uint8Array;
  try {
    k = b64dec(envelope.k);
    sig = b64dec(envelope.s);
  } catch {
    return verdict('INVALID', 'TAMPERED', base);
  }
  if (!(await verifySig(k, new TextEncoder().encode(encode(p)), sig))) return verdict('INVALID', 'TAMPERED', base);
  if (p.subject !== (await subjectOf(k))) return verdict('INVALID', 'SUBJECT', base);
  if (p.issuedAt > now + SKEW_MS) return verdict('INVALID', 'FUTURE', base);
  const chained = envelope.chain.length > 0;
  // shortcut: a chain is never checked here, so it never proves the key; port Verifier.attest to report VALID for files.
  const unproven: Reason = chained ? 'CHAIN_NOT_CHECKED' : opts.known?.(p.subject) ? '' : 'NOT_ATTESTED';
  const rest = { ...base, summary: summarise(p) };
  if (p.expiresAt !== undefined && now > p.expiresAt) {
    return { ...verdict('EXPIRED', unproven, rest), message: `Passport expired on ${new Date(p.expiresAt + IST_MS).toISOString().slice(0, 10)}: ask the rider for a new one.` };
  }
  return unproven === '' ? verdict('VALID', '', rest) : verdict('SIGNATURE_OK_KEY_NOT_VERIFIED', unproven, rest);
}
