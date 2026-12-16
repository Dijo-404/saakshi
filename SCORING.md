# Scoring engine: exact rules

Deterministic, pure Kotlin in `shared/scoring`, 100% unit-tested. **No LLM, no floating point in stored or signed values.**

## Units
- Money: integer **paise** (₹1 = 100).
- Time: epoch **milliseconds** for instants; integer **minutes** for durations.
- Weeks: **ISO weeks, Monday 00:00 to Sunday 23:59:59 IST** (Asia/Kolkata).
- Ratios in signed output: integer **per-mille** (0–1000).

## Inputs
- `segments`: `{id, start, end, kind ∈ RIDING|DROP_OFF|WAITING|OFF_SHIFT, demo}`
- `payouts`: confirmed entries only: `{id, time, amountPaise, kind ∈ PAYOUT|INCENTIVE|TIP|DEDUCTION, sourcePkg, demo}`
- `integrity`: `{id, time, type ∈ MOCK_FIX|TELEPORT|MOTION_MISMATCH, minutes?}`
- `asOf`: the issue instant. Period = the 13 complete ISO weeks before `asOf` (91 days), or fewer if history is shorter.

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
| `earningsPerActiveHourPaise` | (Σ earnings × 60) ÷ Σ activeMin, integer division; 0 if no active minutes |
| `cvPermille` | Coefficient of variation of the weekly earnings (population std ÷ mean) × 1000, rounded half-up; computed in `Long` arithmetic from paise using integer square root |
| `stabilityBand` | `INSUFFICIENT` if weeksCovered < 4; else **A** if cv < 250, **B** if cv < 500, **C** otherwise |
| `unwitnessedWeeks` | Count of weeks with unwitnessed = true |
| `integrity.mockFixes` | Count of MOCK_FIX in the period |
| `integrity.teleports` | Count of TELEPORT |
| `integrity.motionMismatchMin` | Σ MOTION_MISMATCH minutes |
| `demo` | true if any segment or payout in the period has demo = true |

## Signing gate
Signing is refused when any of these hold:
1. Any MOCK_FIX in the 24 h before `asOf` → reason `MOCK_LOCATION_RECENT`
2. weeksCovered = 0 → reason `NO_HISTORY`
3. Any unconfirmed (pending) payout older than 7 days → reason `PENDING_ENTRIES` (asks the rider to confirm or reject them)

## Required unit tests (`shared/scoring/ScoringTest.kt`)
- An empty input gives NO_HISTORY
- One week of data gives INSUFFICIENT
- A median for an odd count and an even count
- A deduction larger than the week's earnings gives negative earnings (allowed, and shown)
- A week boundary at Sunday 23:59 → Monday 00:00 IST
- CV: identical weeks give 0 (band A); alternating 0/2X weeks give 1000 (band C)
- Unwitnessed detection
- A mock fix 23 h ago blocks; one 25 h ago does not block but is counted
- Demo propagation
- Determinism: the same inputs in shuffled order give a byte-identical canonical output
