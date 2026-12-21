# Baselines: each method next to a plain alternative

Every number below was printed by a JVM test in this repo on 20 Dec 2026 (commands at the end). Nothing is estimated. Where a number was not measured, the table says so.

## 1. Payout parser: tuned set vs held-out set

`samples/notifications.json` (30) is the set the regex and `keywords.json` were written against. `samples/heldout.json` (45) was written afterwards, in fresh phrasings: Hinglish in Latin script, Devanagari and Tamil digits, `Rs1240/-`, `₹12,450.5`, multi-amount breakdowns, failed payouts, cashback, future incentives, referral offers, OTPs, loan and insurance ads. `RegexParser` and `keywords.json` are **unchanged** in the commit that adds it, and they must not be tuned to it (otherwise it stops being held out). Labels say what a careful reader takes the text to mean, following the schema in `samples/README.md`, not what the regex returns.

Only a confident result is ever stored (it then waits for the rider to confirm), so a non-confident result counts as NONE. A "money event" is any kind other than NONE.

| Set | Method | n | Exact (kind + amount) | Precision (money events) | Recall (money events) | Amount right when detected | NONE kept NONE |
|---|---|---|---|---|---|---|---|
| `notifications.json` (tuned) | Regex only | 30 | 29/30 (97%) | 100% | 96% | 22/22 | 7/7 |
| `notifications.json` (tuned) | Regex + LLM (emulator replies, merge rule) | 30 | 29/30 (97%) | 100% | 96% | 22/22 | 7/7 |
| `notifications.json` (tuned) | Regex + LLM (Moto g32 replies, Qwen3-0.6B, 21 Dec, merge rule) | 30 | 30/30 (100%) | | | | |
| `heldout.json` (held out) | Regex only | 45 | 33/45 (73%) | 82% | 77% | 23/23 | 10/15 |
| `heldout.json` (held out) | Regex + LLM | 45 | not measured | | | | |

What this says:
- **The 97% on the tuned set does not carry over.** On text it was not written for, the regex alone gets 73% exact. When it does fire on a real money event, the amount is always right (23/23): the amount pattern is solid, the keyword lists are the weak part.
- **Misses (7, recall):** verbs not in the lists (`transferred`, `recovered`, `got`, `added ... as a thank-you`), Hinglish in Latin script (`jama ho gaye`), and messages with several amounts (`Base ₹30 + distance ₹12 = ₹42 credited`), which the regex correctly hands to the LLM.
- **False money events (5, precision; 3 read as PAYOUT, 2 as INCENTIVE):** `Just 3 more orders to unlock ₹120 bonus` (INCENTIVE), `Refer a friend and earn ₹500`, `Your payout of ₹2,600 could not be processed`, `₹20 cashback credited on your recharge`, `incentive of Rs 600 will be credited on Monday` (INCENTIVE). None of these becomes income on its own: every parsed entry is pending until the rider confirms it. They are still the cases to fix next (negation, future tense, referral and cashback traps), and the fix has to be checked against a new held-out set, not this one.
- The "Regex + LLM" row on the tuned set replays the LLM replies recorded on the emulator (`rider/src/test/resources/earnings/parser-emulator.csv`, Qwen2.5-1.5B-Instruct q8 `.litertlm`, see `ml/REPORT.md`) through the shipped merge rule (`shared/earnings/Merge.kt`). It matches the 29/30 in `ml/REPORT.md`. The Moto g32 row replays `parser-moto-g32.csv` the same way (`EvalTest.motoG32RunWithMergeIsNoWorseThanRegex`); only the overall score is asserted there.
- **Regex + LLM on the held-out set is not measured.** The repo has no host-side runner for the LiteRT-LM model (it runs in the app on a phone or emulator), and the emulator run was not repeated tonight. The next step is to add `heldout.json` to the in-app Parser eval (Tester role) and run it on the phone.

## 2. Activity classifier: shipped heuristic vs speed-only threshold

- **Heuristic** (shipped, `shared/shift/Heuristic.kt`): GNSS speed ≥ 4 m/s → VEHICLE; otherwise IMU features (accel magnitude std, mean gyro magnitude).
- **Speed-only** (plain baseline): GNSS speed ≥ 4 m/s (14.4 km/h) → VEHICLE, ≥ 0.5 m/s → WALKING, else STATIONARY; no fix → STATIONARY. It uses the same vehicle cut as the heuristic, so the gap is what the IMU adds.

Windows are made the way the app makes them (`rider/shift/Pipeline.kt`): resampled to 25 Hz, 5 s windows with a 2.5 s stride, and the last fix's speed if it is at most 30 s old. Windows that cross a phase change are left out (they have no single truth). Scores are per window, before the smoother.

**All of this data is SYNTHETIC** (`ml/synth.py`, numpy with fixed seeds, never recorded on a phone). It shows the two methods behave as designed. It says **nothing** about accuracy on real rides: the synthetic vehicle never stops at a signal, and the walk is a clean sine.

Demo ride (`ml/data/sample/demo-ride.csv`, the one Replay uses; VEHICLE 166, WALKING 47, STATIONARY 70 windows):

| GNSS | Classifier | Windows | F1 VEHICLE | F1 WALKING | F1 STATIONARY | Macro F1 | Correct |
|---|---|---|---|---|---|---|---|
| As logged (fix every 5 s) | heuristic | 283 | 1.000 | 1.000 | 1.000 | 1.000 | 283/283 |
| As logged (fix every 5 s) | speed-only | 283 | 1.000 | 1.000 | 1.000 | 1.000 | 283/283 |
| None (location off or indoors) | heuristic | 283 | 1.000 | 1.000 | 1.000 | 1.000 | 283/283 |
| None (location off or indoors) | speed-only | 283 | 0.000 | 0.000 | 0.397 | 0.132 | 70/283 |

Nine synthetic sessions from `ml/synth.py --dataset` (3 persons × 3 phones, random phone rotation, positions POCKET/HOLDER/BAG/HAND, vehicles BIKE/SCOOTER/AUTO_CAR/BUS; VEHICLE 1050, WALKING 309, STATIONARY 414 windows):

| GNSS | Classifier | Windows | F1 VEHICLE | F1 WALKING | F1 STATIONARY | Macro F1 | Correct |
|---|---|---|---|---|---|---|---|
| As logged (fix every 5 s) | heuristic | 1773 | 1.000 | 1.000 | 1.000 | 1.000 | 1773/1773 |
| As logged (fix every 5 s) | speed-only | 1773 | 0.998 | 0.994 | 1.000 | 0.997 | 1769/1773 |
| None (location off or indoors) | heuristic | 1773 | 1.000 | 1.000 | 1.000 | 1.000 | 1773/1773 |
| None (location off or indoors) | speed-only | 1773 | 0.000 | 0.000 | 0.379 | 0.126 | 414/1773 |

What this says: with GNSS, a speed threshold is as good as the heuristic on this data. The heuristic earns its place when there is no fix (location off, indoors, duty-cycled GPS between fixes older than 30 s): speed-only can only say STATIONARY. Whether the IMU part holds up on real roads (traffic stops, potholes, a phone in a bag on a bus) is **not measured**: no real labelled sessions are logged yet (`ml/REPORT.md`).

## Reproduce

```sh
export JAVA_HOME=$HOME/.local/opt/jdk-17.0.21.1+2 PATH=$JAVA_HOME/bin:$PATH   # any JDK 17

# Parser table -> shared/build/baseline/parser.md (also lists every held-out miss)
./gradlew :shared:cleanTest :shared:test --tests 'saakshi.shared.earnings.BaselineTest'

# Classifier table, demo ride -> shared/build/baseline/classifier.md
./gradlew :shared:cleanTest :shared:test --tests 'saakshi.shared.shift.BaselineTest'

# Classifier table, nine synthetic sessions -> shared/build/baseline/classifier-dataset.md
ml/.venv/bin/python ml/synth.py --dataset /tmp/synthds
BASELINE_DATASET=/tmp/synthds ./gradlew :shared:cleanTest :shared:test --tests 'saakshi.shared.shift.BaselineTest'
```

`cleanTest` is there because Gradle does not rerun a passing test when only an environment variable changes.

## Caveats

- `heldout.json` was written by the same team that wrote the regex, after reading its keyword list. That can bias it either way (towards phrasings the author knew it would miss, or away from ones they never thought of). Real notifications from riders, collected with consent and with the text discarded after labelling, would be a fairer test.
- 45 texts is small: one item moves exact accuracy by about 2 points.
- The parser test fails if the tuned-set score drops below 29/30, so it also guards against regressions. It does not assert any held-out score, on purpose: the held-out number is reported, not targeted.
