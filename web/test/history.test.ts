// Run with: node --test web/test/
// Expected values come from kotlin.random.Random and shared/.../replay/History.kt run in jshell against kotlin-stdlib.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { generate, weekly, isoDate, testing } from '../src/mock/history.ts';

test('XorWow matches kotlin.random.Random(seed: Long)', () => {
  const expected: [number, number[]][] = [
    [20000, [3, 4, 0, 1, 28, 1847070172, 0]],
    [20443, [1, 10, 1, 13, 17, 2063896687, 0]],
    [123456789012, [0, 25, 0, 7, 4, 851686597, 0]],
  ];
  for (const [seed, want] of expected) {
    const r = new testing.XorWow(seed);
    assert.deepEqual([r.int(6), r.int(45), r.int(2), r.int(19), r.int(31), r.next(), r.int(1)], want, String(seed));
  }
});

test('sample history weeks match the app for the vector date', () => {
  const now = 1797483600000;
  const g = generate(now);
  assert.equal(isoDate(g.first), '2026-09-21');
  assert.equal(g.segments.length, 3957);
  assert.deepEqual(
    weekly(now).map((w) => w.paise),
    [546500, 563100, 570900, 554700, 503200, 578800, 545000, 561400, 558200, 523200, 556800, 517300, 274100],
  );
});
