// A browser-signed DEMO passport: the sample history of shared/test-vectors (valid-v2 / band-v2 share one score),
// re-dated to now and signed by a fresh WebCrypto P-256 key. demo is always true.
import { encode, type Json } from './canonical.ts';
import { b64enc, file, qr, rawToDer, subjectOf, type Envelope } from './codec.ts';
import { DAY_MS } from './verify.ts';

const VECTOR_ISSUED_AT = 1797483600000;
const CROCKFORD = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';

// Payload of valid-v2.qr.txt with demo = true (band-v2.qr.txt is the same score shown as a range).
const SAMPLE = {
  v: 2,
  app: { pkg: 'in.saakshi.rider', ver: '0.2.0' },
  disclosure: 'FULL',
  expenses: { fuelPaisePerKm: 350, weeklyDistanceMedianM: 52000, weeklyFuelMedianPaise: 18200, weeklyNetMedianPaise: 521800 },
  integrity: { mockFixes: 0, motionMismatchMin: 14, teleports: 1 },
  period: { from: '2026-09-21', to: '2026-12-17' },
  summary: {
    cvPermille: 312,
    daysWorkedTotal: 74,
    earningsPerActiveHourPaise: 10384,
    stabilityBand: 'B',
    unwitnessedWeeks: 0,
    weeklyActiveMinMedian: 3120,
    weeklyIncomeMedianPaise: 540000,
    weeksCovered: 12,
  },
};

const shiftDate = (day: string, days: number) => new Date(Date.parse(day + 'T00:00:00Z') + days * DAY_MS).toISOString().slice(0, 10);

/** Signs any payload object with a WebCrypto key pair; the envelope has no attestation chain. */
export async function seal(p: { [key: string]: Json }, keys: CryptoKeyPair): Promise<Envelope> {
  const spki = new Uint8Array(await crypto.subtle.exportKey('spki', keys.publicKey));
  const raw = new Uint8Array(await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, keys.privateKey, new TextEncoder().encode(encode(p))));
  return { p, s: b64enc(rawToDer(raw)), k: b64enc(spki), chain: [] };
}

export const newKeys = () => crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']) as Promise<CryptoKeyPair>;

// band-v2.qr.txt: the same score shown as a weekly range (disclosure BAND).
const BAND = { max: 600000, min: 500000 };

export async function createDemoPassport(opts: { now?: number; validDays?: 7 | 30 | 90; band?: boolean } = {}): Promise<{ qr: string; file: string; payload: any }> {
  const now = opts.now ?? Date.now();
  const keys = await newKeys();
  const spki = new Uint8Array(await crypto.subtle.exportKey('spki', keys.publicKey));
  const shift = Math.floor((now - VECTOR_ISSUED_AT) / DAY_MS);
  const id = 'PSP-' + Array.from(crypto.getRandomValues(new Uint8Array(6)), (b) => CROCKFORD[b & 31]).join('');
  const payload = {
    ...structuredClone(SAMPLE),
    id,
    subject: await subjectOf(spki),
    issuedAt: now,
    expiresAt: now + (opts.validDays ?? 30) * DAY_MS,
    period: { from: shiftDate(SAMPLE.period.from, shift), to: shiftDate(SAMPLE.period.to, shift) },
    demo: true,
  };
  if (opts.band) {
    const { weeklyIncomeMedianPaise, earningsPerActiveHourPaise, ...summary } = payload.summary;
    const { weeklyNetMedianPaise, ...expenses } = payload.expenses;
    Object.assign(payload, {
      disclosure: 'BAND',
      summary: { ...summary, weeklyIncomeBandPaise: BAND },
      expenses: { ...expenses, weeklyNetBandPaise: BAND },
    });
  }
  const envelope = await seal(payload, keys);
  return { qr: await qr(envelope), file: file(envelope), payload };
}
