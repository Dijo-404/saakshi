// Run with: node --test web/test/
// Expected verdicts mirror shared/src/test/kotlin/saakshi/shared/passport/VerifierTest.kt.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { verifyInput, createDemoPassport } from '../src/lib/passport/index.ts';
import { encode, parse } from '../src/lib/passport/canonical.ts';
import { file, qr, read } from '../src/lib/passport/codec.ts';
import { newKeys, seal } from '../src/lib/passport/demo.ts';

const DAY = 86_400_000;
const ISSUED_AT = 1797483600000;
const OLD_ISSUED_AT = ISSUED_AT - 30 * DAY;
const now = ISSUED_AT + DAY;
const vector = (name: string) => readFileSync(new URL(`../../shared/test-vectors/${name}`, import.meta.url), 'utf8');
const known = () => true;
const check = (name: string, opts: { now?: number; known?: (s: string) => boolean } = {}) => verifyInput(vector(name), { now, ...opts });

test('every vector gets the Kotlin verdict (browser: no trusted keys, chain not checked)', async () => {
  const expected: [string, string, string, boolean][] = [
    ['valid.qr.txt', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', false],
    ['valid.saakshi', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', false],
    ['attested.saakshi', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'CHAIN_NOT_CHECKED', false],
    ['attested-v2.saakshi', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'CHAIN_NOT_CHECKED', false],
    ['tampered-amount.qr.txt', 'INVALID', 'TAMPERED', false],
    ['wrong-key.qr.txt', 'INVALID', 'TAMPERED', false],
    ['demo.qr.txt', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', true],
    ['valid-v2.qr.txt', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', false],
    ['valid-v2.saakshi', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', false],
    ['expired-v2.qr.txt', 'EXPIRED', 'NOT_ATTESTED', false],
    ['band-v2.qr.txt', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', true],
    ['tampered-v2.qr.txt', 'INVALID', 'TAMPERED', false],
    ['unknown-field-v2.qr.txt', 'INVALID', 'UNSUPPORTED', false],
    ['restored-v2.qr.txt', 'SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', false],
  ];
  for (const [name, status, reason, demo] of expected) {
    const v = await check(name);
    assert.deepEqual([v.status, v.reason, v.demo], [status, reason, demo], name);
  }
});

test('known subjects are VALID, as with the app trusted set', async () => {
  for (const name of ['valid.qr.txt', 'demo.qr.txt', 'valid-v2.qr.txt', 'valid-v2.saakshi', 'band-v2.qr.txt', 'restored-v2.qr.txt']) {
    assert.equal((await check(name, { known })).status, 'VALID', name);
  }
  const demo = await check('demo.qr.txt', { known });
  assert.equal(demo.demo, true);
  // A chain the browser cannot check never turns green, like CERT_NOT_PINNED in the app.
  assert.equal((await check('attested-v2.saakshi', { known })).status, 'SIGNATURE_OK_KEY_NOT_VERIFIED');
});

test('figures', async () => {
  const v = await check('valid.qr.txt');
  assert.equal(v.payload.summary.weeklyIncomeMedianPaise, 540000);
  assert.equal(v.summary?.weeklyIncomeMedianPaise, 540000);
  const band = await check('band-v2.qr.txt');
  assert.deepEqual(band.summary?.incomeBandPaise, { min: 500000, max: 600000 });
  assert.deepEqual(band.summary?.netBandPaise, { min: 500000, max: 600000 });
  assert.equal(band.summary?.weeklyIncomeMedianPaise, undefined);
  assert.equal((await check('restored-v2.qr.txt')).summary?.restoredWeeks, 2);
  const tampered = await check('tampered-amount.qr.txt');
  assert.ok(tampered.payload);
  assert.equal(tampered.summary, undefined);
});

test('v2 expiry and INVALID beats EXPIRED', async () => {
  const last = ISSUED_AT + 30 * DAY;
  assert.equal((await check('valid-v2.qr.txt', { known, now: last })).status, 'VALID');
  assert.equal((await check('valid-v2.qr.txt', { known, now: last + 1 })).status, 'EXPIRED');
  assert.equal((await check('expired-v2.qr.txt', { known, now: OLD_ISSUED_AT + 7 * DAY })).status, 'VALID');
  const expired = await check('expired-v2.qr.txt', { now: OLD_ISSUED_AT + 8 * DAY });
  assert.deepEqual([expired.status, expired.reason], ['EXPIRED', 'NOT_ATTESTED']);
  assert.equal((await check('expired-v2.qr.txt', { now: ISSUED_AT })).status, 'EXPIRED');
  assert.equal((await check('expired-v2.qr.txt', { known, now: OLD_ISSUED_AT + 8 * DAY })).reason, '');
  const late = ISSUED_AT + 100 * DAY;
  assert.deepEqual([(await check('tampered-v2.qr.txt', { now: late })).status, (await check('tampered-v2.qr.txt', { now: late })).reason], ['INVALID', 'TAMPERED']);
});

test('issued in the future', async () => {
  assert.equal((await check('valid-v2.qr.txt', { known, now: ISSUED_AT - DAY })).status, 'VALID');
  const v = await check('valid-v2.qr.txt', { known, now: ISSUED_AT - DAY - 1 });
  assert.deepEqual([v.status, v.reason], ['INVALID', 'FUTURE']);
});

test('v1 stale after thirty days', async () => {
  assert.equal((await check('valid.qr.txt', { now: ISSUED_AT + 30 * DAY })).stale, false);
  assert.equal((await check('valid.qr.txt', { now: ISSUED_AT + 31 * DAY })).stale, true);
});

test('unreadable', async () => {
  for (const input of ['', 'hello', 'SAAKSHI1.!!!', 'SAAKSHI1.AAAA', '{"p":{}}', '[1]', '{"p":{},"s":"","k":"","x":1}']) {
    const v = await verifyInput(input, { now });
    assert.deepEqual([v.status, v.reason], ['INVALID', 'UNREADABLE'], input);
  }
});

test('null is never accepted', async () => {
  const text = vector('valid-v2.saakshi');
  const nulled = text.replace(/"expiresAt":[0-9]+/, '"expiresAt":null');
  assert.notEqual(nulled, text);
  assert.equal((await verifyInput(nulled, { now, known })).status, 'INVALID');
});

test('canonical JSON', () => {
  assert.equal(encode({ b: 1, a: [true, 'x"\\\n\u0001é'], '\u{1F600}': 0, '\uFFFF': 0 }), '{"a":[true,"x\\"\\\\\\n\\u0001é"],"b":1,"\uFFFF":0,"\u{1F600}":0}');
  for (const bad of ['1.5', '1e3', '9007199254740993', '{"a":1,"a":2}', 'null', '01', '{"a":1}x']) assert.throws(() => parse(bad), bad);
  assert.equal(parse('-9007199254740992'), -(2 ** 53));
  for (const name of ['valid-v2.saakshi', 'attested.saakshi']) assert.equal(encode(parse(vector(name))), vector(name).trim());
});

test('QR re-encodes from the vector envelope', async () => {
  const e = await read(vector('valid-v2.qr.txt'));
  assert.equal((await verifyInput(await qr(e), { now, known })).status, 'VALID');
  assert.equal((await verifyInput(file(e), { now, known })).status, 'VALID');
});

test('unsupported shapes, correctly signed', async () => {
  const keys = await newKeys();
  const { payload } = await createDemoPassport({ now: ISSUED_AT });
  const edit = (f: (p: any) => void) => {
    const p = structuredClone(payload);
    f(p);
    return p;
  };
  const bad = [
    edit((p) => (p.v = 3)),
    edit((p) => (p.v = 1)),
    edit((p) => (p.extra = 1)),
    edit((p) => delete p.demo),
    edit((p) => (p.demo = 'false')),
    edit((p) => delete p.expiresAt),
    edit((p) => delete p.disclosure),
    edit((p) => (p.disclosure = 'SOME')),
    edit((p) => (p.expiresAt = p.issuedAt + 31 * DAY)),
    edit((p) => (p.expenses.fuelPaisePerKm = 0)),
    edit((p) => (p.expenses.fuelPaisePerKm = 10_001)),
    edit((p) => (p.expenses.extra = 1)),
    edit((p) => delete p.expenses.weeklyNetMedianPaise),
    edit((p) => delete p.summary.weeklyIncomeMedianPaise),
    edit((p) => (p.summary.weeksCovered = 2 ** 31)),
    edit((p) => (p.summary.stabilityBand = 'D')),
    edit((p) => (p.summary.weeklyIncomeBandPaise = { max: 200000 })),
    edit((p) => {
      p.disclosure = 'BAND';
      delete p.summary.weeklyIncomeMedianPaise;
      delete p.summary.earningsPerActiveHourPaise;
      p.summary.weeklyIncomeBandPaise = { min: 539999, max: 540001 };
      delete p.expenses;
    }),
    edit((p) => (p.restored = { weeks: 0, from: ['AAAAAAAAAAAAAAAA'] })),
    edit((p) => (p.restored = { weeks: 1, from: [p.subject] })),
    edit((p) => (p.restored = { weeks: 1, from: ['BBBBBBBBBBBBBBBB', 'AAAAAAAAAAAAAAAA'] })),
  ];
  for (const [i, p] of bad.entries()) {
    const v = await verifyInput(await qr(await seal(p, keys)), { now });
    assert.equal(v.reason, 'UNSUPPORTED', `case ${i}`);
  }
  // A well-formed BAND shape passes the shape check, then fails SUBJECT: it was sealed by another key.
  const band = edit((p) => {
    p.disclosure = 'BAND';
    delete p.summary.weeklyIncomeMedianPaise;
    delete p.summary.earningsPerActiveHourPaise;
    p.summary.weeklyIncomeBandPaise = { min: 500000, max: 600000 };
    delete p.expenses;
  });
  assert.equal((await verifyInput(await qr(await seal(band, keys)), { now })).reason, 'SUBJECT');
});

test('demo passport round trip', async () => {
  const at = Date.UTC(2026, 11, 20, 12);
  const demo = await createDemoPassport({ now: at });
  assert.equal(demo.payload.demo, true);
  assert.ok(demo.qr.startsWith('SAAKSHI1.') && demo.qr.length < 1200, String(demo.qr.length));
  for (const text of [demo.qr, demo.file]) {
    const v = await verifyInput(text, { now: at });
    assert.deepEqual([v.status, v.reason, v.demo], ['SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', true]);
    assert.equal(v.summary?.issuedAt, at);
    assert.equal(v.summary?.expiresAt, at + 30 * DAY);
    assert.equal(v.summary?.periodTo, '2026-12-20');
  }
  assert.equal((await verifyInput(demo.qr, { now: at + 31 * DAY })).status, 'EXPIRED');
  const forged = demo.qr.slice(0, -4) + (demo.qr.endsWith('AAAA') ? 'BBBB' : 'AAAA');
  assert.equal((await verifyInput(forged, { now: at })).status, 'INVALID');
  const other = await createDemoPassport({ now: at });
  assert.notEqual(other.payload.subject, demo.payload.subject);
});

test('demo passport as an income range, like band-v2', async () => {
  const at = Date.UTC(2026, 11, 20, 12);
  const demo = await createDemoPassport({ now: at, validDays: 7, band: true });
  assert.equal(demo.payload.disclosure, 'BAND');
  const v = await verifyInput(demo.qr, { now: at });
  assert.deepEqual([v.status, v.reason, v.demo], ['SIGNATURE_OK_KEY_NOT_VERIFIED', 'NOT_ATTESTED', true]);
  assert.deepEqual(v.summary?.incomeBandPaise, { min: 500000, max: 600000 });
  assert.deepEqual(v.summary?.netBandPaise, { min: 500000, max: 600000 });
  assert.equal(v.summary?.weeklyIncomeMedianPaise, undefined);
  assert.equal(v.summary?.expiresAt, at + 7 * DAY);
});

test('web/public/vectors are byte copies of shared/test-vectors', () => {
  for (const name of ['valid-v2.qr.txt', 'valid-v2.saakshi', 'band-v2.qr.txt', 'demo.qr.txt', 'tampered-amount.qr.txt', 'wrong-key.qr.txt', 'expired-v2.qr.txt']) {
    assert.equal(readFileSync(new URL(`../public/vectors/${name}`, import.meta.url), 'utf8'), vector(name), name);
  }
});
