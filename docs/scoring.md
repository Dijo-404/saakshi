# Scoring engine: exact rules

Deterministic, pure Kotlin in `shared/scoring`, 100% unit-tested. **No LLM, no floating point in stored or signed values.**

## Units
- Money: integer **paise** (₹1 = 100).
- Time: epoch **milliseconds** for instants; integer **minutes** for durations.
- Weeks: **ISO weeks, half-open [Mon 00:00, next Mon 00:00) IST** (Asia/Kolkata).
- Ratios in signed output: integer **per-mille** (0–1000).

## Inputs
- `segments`: `{id, start, end, kind ∈ RIDING|DROP_OFF|WAITING|OFF_SHIFT|AT_JOB, demo, distanceM}` (`distanceM`: metres moved during the segment, D49)
- `payouts`: confirmed entries only: `{id, time, amountPaise, kind ∈ PAYOUT|INCENTIVE|TIP|DEDUCTION, sourcePkg, demo}`. A payout from the in-app Payout Sim (source `in.saakshi.payoutsim`) is always stored with demo = true.
- `pending`: unconfirmed payouts: `{id, time}` (`time` = notification time)
- `integrity`: `{id, time, type ∈ MOCK_FIX|TELEPORT|MOTION_MISMATCH, minutes?, demo}`
- `asOf`: the issue instant.
- `fuelPaisePerKm`: the rider's fuel cost per km in paise, 0 when not set (Settings; typed as rupees with up to 2 decimals and parsed by string, at most ₹100).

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
| `activeMin[w]` | Sum of RIDING + DROP_OFF + WAITING minutes (not OFF_SHIFT or AT_JOB) |
| `ridingMin[w]` | Sum of RIDING minutes |
| `daysWorked[w]` | Days with ≥ 60 active minutes |
| `earningsPaise[w]` | Σ PAYOUT + INCENTIVE + TIP − Σ DEDUCTION |
| `unwitnessed[w]` | true if earningsPaise[w] > 0 and activeMin[w] < 60 |
| `distanceM[w]` | Σ distanceM of active segments. A segment cut at midnight, the period start or `asOf` shares its distance by time: the part [a, b) gets share(b) − share(a), where share(x) = distanceM × (x − start) ÷ (end − start), truncating. Cumulative shares make the parts of a whole segment add up exactly |
| `fuelPaise[w]` | distanceM[w] × fuelPaisePerKm ÷ 1000, truncating |
| `net[w]` | earningsPaise[w] − fuelPaise[w] (may be negative) |

How the rules above and below fit together (`Scoring.score` in `shared/scoring/Scoring.kt`):

```mermaid
flowchart TD
    SEGS["segments (active kinds only: RIDING, DROP_OFF, WAITING)"] --> CLIP["clip to [period start, asOf], cut at each IST midnight"]
    CLIP --> DAY["per-day minutes, floor once per day"]
    CLIP --> DIST["distance share by time, cumulative"]
    DAY --> ACT["activeMin[w], ridingMin[w]"]
    DAY --> DW["daysWorked[w]: days with at least 60 active min"]
    PAYS["confirmed payouts"] --> EARN["earningsPaise[w] = PAYOUT + INCENTIVE + TIP - DEDUCTION"]
    DIST --> DM["distanceM[w]"]
    DM --> FUEL["fuelPaise[w] = distanceM x rate / 1000"]
    EARN --> NET["net[w] = earnings - fuel"]
    FUEL --> NET
    ACT --> UNW["unwitnessed[w]: earnings > 0 and activeMin < 60"]
    EARN --> UNW
    ACT --> COV["covered weeks: activeMin > 0"]
    COV --> SUM["summary: weeksCovered, medians (lower median), per-hour rate, cvPermille, stabilityBand"]
    EARN --> SUM
    UNW --> SUM
    COV --> EXP["expenses (only when rate > 0): distance, fuel and net medians"]
    NET --> EXP
    INTEG["integrity events in [period.from, asOf]"] --> CNT["integrity counts"]
    SUM --> SCORE["Score"]
    EXP --> SCORE
    CNT --> SCORE
```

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

## Expenses (only when fuelPaisePerKm > 0)
Over the same weeks as income (activeMin > 0), lower median for even counts:
| Field | Rule |
|---|---|
| `fuelPaisePerKm` | The rider's rate |
| `weeklyDistanceMedianM` | Median of distanceM[w] |
| `weeklyFuelMedianPaise` | Median of fuelPaise[w]. Fuel rises with distance, so this always equals the fuel of `weeklyDistanceMedianM` |
| `weeklyNetMedianPaise` | Median of net[w] (a BAND passport carries its band instead, `passport.md`) |

Distance comes from GPS on a real shift (haversine between accepted fixes, D49). Replay derives it from logged speed; sample history uses 300 m per riding minute. Both stay demo.

## Signing gate
Signing is refused when any of these hold. The gate returns every failing reason in this order; the UI shows the first.
1. Any non-demo MOCK_FIX in (asOf − 24 h, asOf] → reason `MOCK_LOCATION_RECENT`. Demo integrity events never block.
2. weeksCovered = 0 → reason `NO_HISTORY`
3. Any `pending` payout whose notification time is more than 7 days before `asOf` → reason `PENDING_ENTRIES` (asks the rider to confirm or reject them)

```mermaid
flowchart TD
    START["Generate passport at asOf"] --> M{"non-demo MOCK_FIX in (asOf - 24 h, asOf]?"}
    M -- yes --> R1["add MOCK_LOCATION_RECENT"]
    M -- no --> H
    R1 --> H{"weeksCovered = 0?"}
    H -- yes --> R2["add NO_HISTORY"]
    H -- no --> P
    R2 --> P{"pending payout older than 7 days?"}
    P -- yes --> R3["add PENDING_ENTRIES"]
    P -- no --> D
    R3 --> D{"any reason?"}
    D -- yes --> REF["refused: UI shows the first reason, nothing is signed"]
    D -- no --> SIGN["build payload and sign"]
```

`Gate.check` in `shared/scoring/Gate.kt`. The coach (below) reads the same reasons.

## Restored weeks (D53)
`Scoring.score(..., self)` takes the current key's subject. A week is **restored** when any segment counted in it (an active kind, inside the period) or any confirmed payout counted in it has a non-empty `origin` other than `self`. `Score.restored` = `{weeks, from}` when at least one week is restored: `weeks` = the number of restored weeks, `from` = the distinct origins of those rows, sorted, the first 4. It goes into the v2 payload as `restored` (`passport.md`); no restored week, no field. Rows recorded on this phone have an empty origin. Each `Week` also carries `demo` (any counted demo segment, demo payout or Payout Sim payout) for the JSON export (D55).
Tests: `ScoringTest.restoredWeeksCountOtherKeysOnly`, `restoredKeepsAtMostFourOrigins`, `weekDemoFollowsItsOwnRows`.

## Coach rules
`Coach.tips(score, refusals, integrity, pending, asOf)` in `shared/coach/Coach.kt` (D51). **`READY`** ("Your passport is ready to show a lender") comes first whenever the gate passes (no refusals), weeksCovered ≥ 4, the band is A or B, unwitnessedWeeks = 0, there are no integrity issues (the `KEEP_GPS` condition below) and no pending entries; the tips below that still apply (only `STEADY_TO_A` and `WEEKS_TO_FULL` can) follow it as secondary. Otherwise the candidate tips below, in this order. At most 3 are shown either way; one of the rules below always applies when `READY` does not. The card carries a DEMO label when the score is built from demo data (`Score.demo`). Arguments are integers; the app words them.
1. `MOCK_WAIT(hours)`: gate reason `MOCK_LOCATION_RECENT`. hours = ceil((last non-demo MOCK_FIX at or before asOf + 24 h − asOf) / 1 h), clamped to 1..24
2. `CONFIRM_PENDING(n)`: n = pending entries > 0 (any age, not only those older than 7 days)
3. `WEEKS_TO_BAND(k)`: weeksCovered < 4 (band INSUFFICIENT; covers `NO_HISTORY`), k = weeksUntil(4)
4. `NO_INCOME`: weeksCovered > 0 and Σ earningsPaise over covered weeks ≤ 0 (cv is pinned to 1000 there, so no variation tip)
5. `KEEP_GPS(teleports, motionMismatchMin)`: either > 0, counting only non-demo events in [period.from 00:00 IST, asOf] (demo events never count against the rider, as in the gate)
6. `KEEP_TRACKING(unwitnessedWeeks)`: unwitnessedWeeks > 0
7. `STEADY_TO_A(pct, 25)` for band B, `STEADY_TO_B(pct, 50)` for band C, unless `NO_INCOME`: pct = ceil(cvPermille / 10), so it never reads as already under the threshold
8. `WEEKS_TO_FULL(k)`: weeksCovered ≥ 4 and k = weeksUntil(13) > 0

weeksUntil(target): the weeks the rider still has to work, the current week included if it has no active minutes yet, until the rolling 13-week window holds `target` weeks with activeMin > 0. Older weeks leave the window, so a gap keeps counting until it drops out: 12 covered weeks with the gap two weeks ago need 11 more, not 1.
Tests: `shared/src/test/kotlin/saakshi/shared/coach/CoachTest.kt` (each rule, order, the 3-tip cap, gaps in the window, demo and out-of-period integrity events ignored, `READY` first with growth tips after it, and each blocker that keeps `READY` away).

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

`FuelTest.kt`:
- The rate parses by string ("3.5" → 350, "" → 0 = off; "3.505", "-1", "1e2", ".5" and over ₹100 rejected)
- Fuel truncates; distance sums per week and splits a segment across midnight by time
- No rate gives no expenses; medians over covered weeks only; an even count takes the lower median; net can go negative
- The fuel median equals the fuel of the median distance

## Loan affordability guide (not signed)
Shown to the lender on the result screen (VALID, and UNVERIFIED with a "key not verified" caveat; never INVALID or EXPIRED) and in the PDF report. It is computed on the lender's phone from the verified payload and is never part of the signed data. Code: `shared/loan/Afford.kt`, tests in `AffordTest.kt`.

| Step | Rule |
|---|---|
| Income | One weekly figure in paise, picked in one place (`lender/Loan.kt` `loanIncome`). FULL: `expenses.weeklyNetMedianPaise` (net after fuel) when present, else `summary.weeklyIncomeMedianPaise`. BAND (D48): the lower bound (`min`) of `expenses.weeklyNetBandPaise` when present, else of `summary.weeklyIncomeBandPaise`; the lowest band has no `min` → no guide, "weekly income below ₹2,000". If that net band is the lowest one, the note says "weekly net income after fuel below ₹2,000". The basis note names the source: median income, net income after fuel, lower end of the range, or lower end of the net range after fuel (`Basis` in `lender/Loan.kt`; `ReportTest.loanIncomePicksOneSourcePerPassport`, `loanBasisNamesTheSource`) |
| No guide | income ≤ 0 → "no positive weekly income"; income > 10^12 paise → "outside the supported range"; band `INSUFFICIENT` or weeksCovered < 4 → "needs at least 4 weeks"; unwitnessedWeeks ≥ weeksCovered → no guide |
| Monthly income | `weekly × 52 / 12`, truncated |
| Base share (per-mille) | Band A 400, B 300, C 200 |
| Unwitnessed weeks | `share = base × (weeksCovered − u) / weeksCovered`, truncated, with u = unwitnessedWeeks clamped to 0..weeksCovered (an unwitnessed week can have 0 active minutes, so it need not be one of the covered weeks; the clamp keeps the rule defined). A passport with 3 of 13 weeks unwitnessed in band A uses 307 |
| Max EMI | `monthly × share / 1000`, truncated (paise) |
| Principal | Standard annuity with r = rateBps / 120000 per month: `P = EMI × ((1+r)^n − 1) / (r (1+r)^n)`, computed exactly as a BigInteger fraction `EMI × (N^n − D^n) × D / (b × N^n)` (D = 120000, N = D + b), floored, then rounded down to whole rupees. Rate 0: `P = EMI × n` |
| Lender inputs | Tenure 6, 12, 18 or 24 months (default 12); annual rate in whole percent 0–100 (default 24). The PDF uses the defaults |

Example: ₹5,000 a week, band A, 13 weeks, 12 months at 24 % → monthly ₹21,666.66, EMI ₹8,666.66, principal ₹91,652.

## Open questions
- O1: per-order earnings and weekly settlement notices from the same platform both count; the rider rejects duplicates at confirm time. Revisit after Round 2.
