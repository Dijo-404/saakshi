# Scoring engine: exact rules

Deterministic, pure Kotlin in `shared/scoring`, 100% unit-tested. **No LLM, no floating point in stored or signed values.**

## Units
- Money: integer **paise** (₹1 = 100).
- Time: epoch **milliseconds** for instants; integer **minutes** for durations.
- Weeks: **ISO weeks, half-open [Mon 00:00, next Mon 00:00) IST** (Asia/Kolkata).
- Ratios in signed output: integer **per-mille** (0–1000).

## Inputs
- `segments`: `{id, start, end, kind ∈ RIDING|DROP_OFF|WAITING|OFF_SHIFT, demo}`
- `payouts`: confirmed entries only: `{id, time, amountPaise, kind ∈ PAYOUT|INCENTIVE|TIP|DEDUCTION, sourcePkg, demo}`. A payout from the in-app Payout Sim (source `in.saakshi.payoutsim`) is always stored with demo = true.
- `pending`: unconfirmed payouts: `{id, time}` (`time` = notification time)
- `integrity`: `{id, time, type ∈ MOCK_FIX|TELEPORT|MOTION_MISMATCH, minutes?, demo}`
- `asOf`: the issue instant.

## Period
- The 13 ISO weeks ending with the week that contains `asOf`. The current week counts as a partial week.
- `period.from` = Monday of the later of (asOf's week − 12 weeks) and the week of the earliest segment or payout.
- `period.to` = asOf's IST date. Both dates are inclusive in the passport.
- Integrity counts cover [period.from 00:00 IST, asOf].

## Time bucketing
- Clip segments at each IST midnight; each part goes to its own day and week.
- Minutes = floor(Σ ms in the bucket / 60 000), once per bucket. `daysWorked` uses the same per-day sums.
- Payouts and integrity events go by their `time`.

## Per-week metrics (for each week w)
| Metric | Rule |
|---|---|
| `activeMin[w]` | Sum of RIDING + DROP_OFF + WAITING minutes |
| `ridingMin[w]` | Sum of RIDING minutes |
| `daysWorked[w]` | Days with ≥ 60 active minutes |
| `earningsPaise[w]` | Σ PAYOUT + INCENTIVE + TIP − Σ DEDUCTION |
| `unwitnessed[w]` | true if earningsPaise[w] > 0 and activeMin[w] < 60 |

## Passport summary
| Field | Rule |
|---|---|
| `weeksCovered` | Number of weeks in the period with activeMin > 0 |
| `weeklyIncomeMedianPaise` | Median of earningsPaise over weeks with activeMin > 0 (lower median for even counts, so it stays an integer) |
| `weeklyActiveMinMedian` | Median of activeMin over the same weeks |
| `daysWorkedTotal` | Σ daysWorked |
| `earningsPerActiveHourPaise` | (Σ earnings × 60) ÷ Σ activeMin over weeks with activeMin > 0; `/` truncates toward zero; 0 if no active minutes |
| `cvPermille` | Over weeks with activeMin > 0: n = count, S = Σx, Q = Σx² (x = earningsPaise). If S ≤ 0 → 1000. Else floor((isqrt(4·10⁶·(n·Q − S²)) + S) ÷ (2·S)) in `BigInteger` (population std ÷ mean × 1000, half-up). No upper cap |
| `stabilityBand` | `INSUFFICIENT` if weeksCovered < 4; else **A** if cv < 250, **B** if cv < 500, **C** otherwise |
| `unwitnessedWeeks` | Count of weeks with unwitnessed = true |
| `integrity.mockFixes` | Count of MOCK_FIX in the period (demo events included) |
| `integrity.teleports` | Count of TELEPORT |
| `integrity.motionMismatchMin` | Σ MOTION_MISMATCH minutes |
| `demo` | true if any segment, payout or integrity event in the period has demo = true |

## Signing gate
Signing is refused when any of these hold. The gate returns every failing reason in this order; the UI shows the first.
1. Any non-demo MOCK_FIX in (asOf − 24 h, asOf] → reason `MOCK_LOCATION_RECENT`. Demo integrity events never block.
2. weeksCovered = 0 → reason `NO_HISTORY`
3. Any `pending` payout whose notification time is more than 7 days before `asOf` → reason `PENDING_ENTRIES` (asks the rider to confirm or reject them)

## Coach rules
`Coach.tips(score, refusals, integrity, pending, asOf)` in `shared/coach/Coach.kt` (D51). Candidate tips in this order; the first 3 are shown. If none apply, the single tip is `READY` ("Your passport is ready to show a lender"). Arguments are integers; the app words them.
1. `MOCK_WAIT(hours)`: gate reason `MOCK_LOCATION_RECENT`. hours = ceil((last non-demo MOCK_FIX at or before asOf + 24 h − asOf) / 1 h), clamped to 1..24
2. `CONFIRM_PENDING(n)`: n = pending entries > 0 (any age, not only those older than 7 days)
3. `WEEKS_TO_BAND(k)`: weeksCovered < 4 (band INSUFFICIENT; covers `NO_HISTORY`), k = weeksUntil(4)
4. `NO_INCOME`: weeksCovered > 0 and Σ earningsPaise over covered weeks ≤ 0 (cv is pinned to 1000 there, so no variation tip)
5. `KEEP_GPS(teleports, motionMismatchMin)`: either > 0, counting only non-demo events in [period.from 00:00 IST, asOf] (demo events never count against the rider, as in the gate)
6. `KEEP_TRACKING(unwitnessedWeeks)`: unwitnessedWeeks > 0
7. `STEADY_TO_A(pct, 25)` for band B, `STEADY_TO_B(pct, 50)` for band C, unless `NO_INCOME`: pct = ceil(cvPermille / 10), so it never reads as already under the threshold
8. `WEEKS_TO_FULL(k)`: weeksCovered ≥ 4 and k = weeksUntil(13) > 0

weeksUntil(target): the weeks the rider still has to work, the current week included if it has no active minutes yet, until the rolling 13-week window holds `target` weeks with activeMin > 0. Older weeks leave the window, so a gap keeps counting until it drops out: 12 covered weeks with the gap two weeks ago need 11 more, not 1.
Tests: `shared/src/test/kotlin/saakshi/shared/coach/CoachTest.kt` (each rule, order, the 3-tip cap, gaps in the window, demo and out-of-period integrity events ignored).

## Required unit tests (`shared/src/test/kotlin/saakshi/shared/scoring/ScoringTest.kt`)
- An empty input gives NO_HISTORY
- One week of data gives INSUFFICIENT
- Data only in the current week → weeksCovered 1, INSUFFICIENT, signs
- A median for an odd count and an even count
- A deduction larger than the week's earnings gives negative earnings (allowed, and shown)
- Week boundary: a segment Sun 23:30 → Mon 00:30 IST gives 30 min to each week
- CV: identical weeks give 0 (band A); alternating 0/2X weeks give 1000 (band C); mean = 0 and mean < 0 give 1000
- Unwitnessed detection
- A mock fix 23 h ago blocks; one 25 h ago does not block but is counted; a demo mock fix 1 h ago does not block
- Several failing gate checks return all reasons in order
- Demo propagation
- Determinism: the same inputs in shuffled order give a byte-identical canonical output

## Open questions
- O1: per-order earnings and weekly settlement notices from the same platform both count; the rider rejects duplicates at confirm time. Revisit after Round 2.
