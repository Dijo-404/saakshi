# Anomaly flags

Soft checks on the rider's own records, in `shared/integrity/Anomaly.kt` (`Anomalies.check`). They are
deterministic Kotlin, run on the phone, and **never refuse a passport**: the gate (`scoring/Gate.kt`) is unchanged.
They are not in the signed payload either. The rider sees them on the Passport tab, as a warning card near
Generate and, once a passport is issued, inside its explanation (the "why" text). Each flag keeps the IDs of the
events behind it, shown as `Entries: #id`.

| Flag | Rule | Event IDs |
|---|---|---|
| `BACKDATED` | A payout was added after one dated more than **48 h** later (`BACKDATE_MS`) | the late payout, then the later-dated one stored before it |
| `PAYOUT_WITHOUT_SHIFT` | An earning (payout, incentive or tip; not a deduction) with no on-shift segment (RIDING, DROP_OFF or WAITING) overlapping the **12 h** before it (`SHIFT_WINDOW_MS`) | the payout |
| `INCOME_JUMP` | A week earning more than **3×** (`JUMP_FACTOR`) the median of the earlier weeks with earnings, once there are at least **3** such weeks (`MIN_PRIOR_WEEKS`) | the week's payouts |

## Choices and limits

- **No capture time per payout.** The payouts table stores the payout's own time only, so `BACKDATED` uses
  insertion order (row id) as a lower bound on when a row was recorded. Live notifications and manual entries are
  stored with the time they arrive, so in practice this catches a phone clock moved forward and back again, or a
  notification read long after it was posted; a back-dated row stored before any later-dated row exists is not caught. Adding a `recordedAt` column (with a Room migration and `Rows.LATER`) would close that gap.
- **Restored rows and the sample history are skipped** by `BACKDATED` (origin set, or source `in.saakshi.demo`):
  both re-add old rows in bulk by design. They still count for the other two rules.
- **Demo rows are flagged like real ones** (Payout Sim and Replay rows included) and the card shows the DEMO mark
  when any flag comes from demo data.
- **Boundaries:** exactly 48 h late is not flagged; a shift ending exactly 12 h before the payout counts; a week at
  exactly 3× the median is not flagged. An even number of prior weeks uses the mean of the middle two (integer paise).
- Weekly payouts that settle days after the work will show `PAYOUT_WITHOUT_SHIFT`; that is why it is a flag and not a refusal.

Tests: `shared/src/test/kotlin/saakshi/shared/integrity/AnomalyTest.kt` covers each rule and its boundaries.
