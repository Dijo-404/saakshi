# Gig types: who Saakshi works for

Saakshi started with delivery riders. The same loop (record work time, catch payout notifications, sign an Income Passport) fits most gig work in India. The worker picks a **work profile** in onboarding (after the role step) or in Settings → Your kind of work. Default: Delivery.

The profile is a local setting (`Prefs.work`, enum `shared/model/Work.kt`). It is **not** in the signed passport payload, so `shared/test-vectors` and the verifier are unchanged (decision D56).

## Profiles and capture modes

| Profile | Examples | Capture mode |
|---|---|---|
| `DELIVERY` | food, grocery, parcel | `MOTION` |
| `RIDE_HAILING` | bike taxi, auto, cab | `MOTION` |
| `LOGISTICS` | tempo, porter, movers, goods trips | `MOTION` |
| `HOME_SERVICES` | beauty, cleaning, repairs, electrician or plumber visits | `VISITS` |
| `CARE_DOMESTIC` | domestic help, cook, caregiver, nanny | `VISITS` |
| `FREELANCE_ONLINE` | remote tasks, design, tutoring, data work | `PAYOUT_ONLY` |

- **MOTION**: as before. Accelerometer and gyroscope batches, duty-cycled GPS, the activity classifier, `RIDING` / `DROP_OFF` / `WAITING` segments, integrity checks (mock location, teleport, motion mismatch).
- **VISITS**: the same pipeline and the same segment kinds plus `AT_JOB`, so the classifier contract is unchanged. `WAITING` already counts as work time in `ScoringEngine` (`docs/scoring.md`); the Shift timeline labels it **"At a job"**, because standing still at a customer's home is the job. The worker starts a shift when leaving for the first job and stops it after the last. Inside a shift, other time not moving is `AT_JOB` however long it lasts (`Segmenter.label(stillIsWork = true)`): the timeline shows it as "At a job (not in hours)" and the anomaly check treats it as shift time, but `ScoringEngine` does not count it as active minutes. The work profile is a local, unsigned setting and a phone lying still is not evidence of work, so a 2 h job adds hours only for the time the phone saw movement. MOTION keeps the 45 min rule and has no `AT_JOB`.
- **PAYOUT_ONLY**: no GPS at all (`ShiftService` never requests location, the "GPS off" warning is hidden). Income comes from payout notifications. A shift is optional and started by hand; while it runs it uses only the motion sensors. Time not moving in that shift is `AT_JOB`, as for VISITS: shown on the timeline and counted as shift time for the anomaly check, not as active minutes. Picking this profile mid-shift drops GPS at the next motion change. Android still asks for the location permission before a shift starts, because `ShiftService` is a location-type foreground service; no fixes are requested.

## Payout notifications

`RegexParser` keywords (`shared/src/main/resources/earnings/keywords.json`) cover ride fares, porter trip payouts, home-service job payouts, monthly salary credits, bank transfers and milestone releases for online work, tips, incentives and reimbursements, plus Hinglish (`jama`, `bhugtan`) and Hindi (`मिले`, `भुगतान`). Traps keep cash-to-deposit and future money out: `jama karein`, `jama karna`, `मिलेंगे`, `भुगतान करें`.

`samples/notifications_more.json` holds 30 fictional notifications from five made-up platforms (RideKar Driver, HaulMate Partner, TidyNest Pro, KinCare Helper, TaskLoom), each with the expected parse. `RegexParserTest.moreGigTypes` requires all 30 on the regex path alone; `samples/notifications.json` still scores as before. The Payout Sim (Tester role) sends both files; every sim payout is demo.

## What a lender sees

The passport has the same fields for every profile: weekly income median, stability band, weeks covered, work minutes, earnings per work hour, integrity counts, DEMO label. It does not say which profile the worker chose.

## Limits

- **Income counts only in weeks with recorded work time** (`docs/scoring.md`, unchanged). A payout-only worker who never starts a shift gets "No work time counted yet". The Shift screen says to start a shift while working.
- **VISITS** uses the same classifier and heuristic as delivery; it has not been trained on home or care work. Walking between rooms may show as short `DROP_OFF` segments. Those still count as work minutes, as `RIDING`, `DROP_OFF` and `WAITING` all do; `AT_JOB` does not.
- **PAYOUT_ONLY** has no GPS, so there are no mock-location or teleport checks and no activity evidence beyond the optional shift. The passport still shows income consistency from confirmed payouts.
- Salaried domestic work paid in cash leaves no notification; it needs a manual entry.
- The fuel line (Settings → fuel rate) only makes sense for MOTION profiles; leave it at 0 otherwise.
