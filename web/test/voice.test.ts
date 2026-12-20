// Run with: node --test web/test/
// The Ask tab: shared/voice/Intents.kt keyword rules and rider/voice/Answers.kt sums.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { answer, match } from '../src/mock/voice.ts';

test('intents match the app’s keyword rules', () => {
  assert.equal(match('How much did I earn this week?', 'en'), 'EARNINGS_WEEK');
  assert.equal(match('How many hours this week', 'en'), 'HOURS_WEEK');
  assert.equal(match('Is my passport ready', 'en'), 'PASSPORT_STATUS');
  assert.equal(match('इस हफ्ते कितना कमाया', 'hi'), 'EARNINGS_WEEK');
  assert.equal(match('hello', 'en'), null);
});

test('answers sum the ledger in IST weeks and months', () => {
  const wed = Date.UTC(2026, 11, 16, 6); // Wed 16 Dec 2026, 11:30 IST
  const mondayIst = Date.UTC(2026, 11, 13, 18, 30); // Mon 14 Dec 00:00 IST
  const payouts = [
    { time: mondayIst - 1, paise: 1000 },
    { time: mondayIst, paise: 124050 },
    { time: wed - 60_000, paise: 500 },
  ];
  assert.deepEqual(answer('EARNINGS_WEEK', { segments: [], payouts }, wed), { kind: 'earned', intent: 'EARNINGS_WEEK', paise: 124550, demo: true });
  assert.equal((answer('EARNINGS_MONTH', { segments: [], payouts }, wed) as { paise: number }).paise, 125550);
  assert.deepEqual(answer('EARNINGS_TODAY', { segments: [], payouts: [] }, wed), { kind: 'earned', intent: 'EARNINGS_TODAY', paise: 0, demo: false });
  const segments = [{ start: mondayIst - 30 * 60_000, end: mondayIst + 90 * 60_000 }];
  assert.deepEqual(answer('HOURS_WEEK', { segments, payouts }, wed), { kind: 'worked', minutes: 90, demo: true });
  assert.deepEqual(answer('PASSPORT_STATUS', { segments: [], payouts }, wed), { kind: 'passport', ready: false });
});
