# Changelog

All notable changes to Saakshi. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). From 0.3.0, versions are the rider app's `versionName` (`rider/build.gradle.kts`). 0.1.0 and 0.2.0 are changelog milestones: the APKs built at both already reported `versionName` 0.2.0. Decision numbers (D) are in `docs/architecture.md`; feature numbers (F) are in `docs/prd.md`.

## [0.4.0] - 2026-12-20

Round 2 update, after the first submission the same day. The APK was rebuilt from `main` on 21 Dec 2026 to include the last fixes below.

### Added
- Six kinds of gig work (D56). At setup or in Settings the worker picks delivery, rides, logistics, home services, care and domestic work, or online freelance work. Each sets a capture mode: MOTION (motion and GPS, as before), VISITS (same timeline; still time reads "At a job") or PAYOUT_ONLY (GPS off; income from confirmed payouts). The choice is a local setting and is not signed. Delivery stays the default. See `docs/gig-types.md`.
- The regex parser reads ride fares, porter trips, job payouts, salary credits, transfers and milestones in English, Hindi, Hinglish and Tamil, with new traps for cash-to-deposit and future-money texts. 30 more fictional samples in `samples/notifications_more.json`, all parsed by regex alone.
- Anomaly flags (D57, `shared/integrity/Anomaly.kt`): BACKDATED (a payout stored after one dated more than 48 h later), PAYOUT_WITHOUT_SHIFT (an earning with no on-shift segment in the 12 h before it) and INCOME_JUMP (a week above 3× the median of at least 3 earlier earning weeks). Each keeps the IDs of its events and its DEMO mark. Shown on the Passport tab and in the passport's explanation. Flags never refuse a passport and are not signed. Strings in English, Tamil and Hindi. See `docs/anomaly.md`.
- Bank credit SMS cross-check. The worker shares or pastes a bank credit SMS; no SMS permission is asked. Only the amount in paise, the day, the last 4 account digits and a hash of the reference are kept. A credit matches a confirmed payout on exact amount, from the payout day to 3 days after, one to one; deductions never match, and demo credits only back demo payouts. Earnings shows a Bank-matched badge and a count. New `bank` table (DB v6, `MIGRATE_5_6`), cleared by Delete my data and not included in `.saakshibak` backups. Payout Sim has "Send sample bank SMS" (DEMO). Fictional samples in `samples/bank_sms.json`. See `docs/bank-sms.md`.
- Property and fuzz tests in `shared`: 10,000 seeded random histories through `ScoringEngine` checked against a per-week recomputation; 5,000 random JSON trees round-trip through canonical JSON; 3,000 single-field changes to signed passports all INVALID; 14,000 damaged QR and `.saakshi` texts never crash; parser and segmenter fuzzed with 20,000 inputs each.
- Tests that run on a phone (`rider/src/androidTest`, 13 tests): Keystore sign then verify VALID, tamper and wrong key INVALID, QR and `.saakshi` round trips, `shared/test-vectors` on the device, fake GPS refused with `MOCK_LOCATION_RECENT`, SQLCipher store round trip. 13/13 passed on a Moto g32 (Android 13). See `docs/phone-tests.md`.
- Baselines in `docs/baseline.md`: regex parser 29/30 on the tuned set vs 33/45 on 45 held-out texts (`samples/heldout.json`); heuristic classifier vs a plain speed threshold on synthetic data (tie with GPS; 1.000 vs 0.13 macro F1 without GPS).
- Website in `web/` at https://saakshi-passport.vercel.app: what Saakshi does, a browser demo that signs a DEMO passport with WebCrypto, and a browser verifier for QR text or a `.saakshi` file. The attestation chain is checked only in the app, so the browser's best result is yellow. See `docs/site.md`.
- The website demo opens a phone running a mock-mode copy of the app: onboarding, the Tester tabs, Payout Sim, sample history and the Ask tab, in English, Tamil and Hindi. It signs a DEMO passport with WebCrypto, and "Check it as a lender" verifies it.
- The website shows its proof as data tables and stat strips, the verifier shows each check as a step, and a first-visit boot screen and skeletons cover loading.
- Moto g32 benchmarks in `ml/REPORT.md`, `README.md` and `docs/ml.md` (v0.3.1 build): heuristic classifier median 14 µs, CNN 0.44 ms on CPU and 2.6 ms on GPU, passport generation 286 ms, verification 52 ms, English STT about 0.3× real time. On-phone LLM attempts are recorded; LLM latency is not measured.

### Changed
- Version 0.4.0 (versionCode 4).
- The Rider role is now labelled "Worker" (role id `RIDER` unchanged). README and docs speak of gig workers, not only riders.
- The website uses a text-mode, monochrome layout with no web fonts. The `motion` dependency is dropped for CSS transitions; reduced motion stops all movement.
- Home services, care and online freelance work (VISITS and PAYOUT_ONLY) show still time inside a shift as "At a job (not in hours)" (new segment kind `AT_JOB`) instead of "Not moving (not counted)", and the anomaly check treats it as shift time. It adds no active minutes: the work profile is not signed, so it must not raise the passport's hours. Delivery, rides and logistics (MOTION) keep the 45 min rule.
- Vercel builds the site from `web/` (Root Directory), and a CLI deploy from the repo root uploads only `web/` (`.vercelignore`).

### Fixed
- A `.saakshi` file nested very deeply (for example 200,000 `[`) crashed `Verifier.verify` with StackOverflowError. `Canonical` now refuses JSON nested deeper than 32 levels; real passports nest about 4.
- Switching to online freelance work during a running shift left GPS on for the rest of the shift. GPS now turns off at the next motion change.
- PAYOUT_WITHOUT_SHIFT no longer flags every payout of an online freelance (PAYOUT_ONLY) worker.
- LLM parser: when inference fails on the GPU or NPU after a successful load (seen on a Moto g32's Adreno 610 with Gemma 4 E2B: `Invalid work group size`), the parser now retries on the next accelerator instead of failing every call.
- The backup passphrase labels no longer wrap and overlap the field at large font sizes. The 8-character rule moves under the field, and the Tamil confirm label is shorter.
- A failed 3D or mock-app chunk no longer blanks the website, and printing shows every section.
- LLM parser: thinking models (Qwen3) spent the whole 40-token budget thinking and returned nothing; thinking is now off. On a Moto g32 Qwen3-0.6B now parses in about 43 s, 19/30 alone and 30/30 with the regex merge rule (`ml/REPORT.md`).
- Voice: Tamil and Hindi transcripts were cut off mid-sentence because sherpa-onnx stops Whisper at 6 tokens per second of audio. The cap is now 30; on a Moto g32 every test clip runs to the end (Hindi CER 3.5 %, Tamil 8.9 %).

## [0.3.1] - 2026-12-20

### Fixed
- Passport card back: a long value (for example "Not enough recorded work to compute") no longer squeezes its label to one letter per line. Labels and values share the row, values sit against the right edge and long ones wrap.
- Passport card back scrolls, so taller Tamil rows no longer cut off "Stability band". Checked on an emulator in English, Tamil and Hindi.

## [0.3.0] - 2026-12-20

Round 2 submission build.

### Added
- Passport payload v2 (D47, F21). New passports carry `"v": 2` and `expiresAt`. The rider picks 7, 30 (default) or 90 days on the Passport tab. The verifier shows a new orange **EXPIRED** status once that date has passed. INVALID still wins over EXPIRED. v1 passports verify as before.
- Income range instead of exact figures (D48, F22). "Show an income range instead of exact figures" on the Passport tab issues a BAND passport. It carries fixed weekly income and net income bands and no exact income field. The lender screen and the PDF say the rider chose a range.
- Fuel cost and net income (D49, F23). Shift distance is stored per segment (DB v4) from GPS fixes, or from replay speed when a log has no coordinates. Settings → Fuel cost per km sets the rate. Earnings shows a weekly fuel line. The lender sees distance, fuel and net weekly income.
- Restored weeks in the passport. The v2 payload has an optional `restored {weeks, from}` block. The lender result, PDF, Recent checks and the passport card say how many weeks came from another key's backup.
- Loan affordability guide on the lender result (D50, F24). It shows the largest safe monthly EMI and the loan it repays, for 6, 12, 18 or 24 months at a rate the lender types. It uses net income after fuel when the passport has it, else income; a range passport uses the lower end. Exact annuity maths in `shared/loan`. Shown for VALID and UNVERIFIED (with a caveat) only, and in the PDF. Never signed.
- Loan-readiness coach on the Passport tab (D51, F25). Up to 3 rule-based tips, such as how many more steady weeks fill the 13-week period. "Ready to show a lender" comes first once nothing blocks. DEMO label on demo data. No LLM.
- Quick Settings Shift tile (D52, F26). Starts or ends a shift from the panel. Unavailable in the Lender role and before setup.
- Encrypted backup and restore of the rider's records (D53, F27). Settings → Back up records writes a `.saakshibak` file: AES-256-GCM, passphrase of at least 8 characters, signed and attested with the passport key. Restore merges by content in one transaction and reports what it added.
- Shift start suggestion (D54, F28). Opt-in. When Play services activity transitions see the rider start riding, a notification asks "Start your shift?". It never starts a shift without the tap, and posts at most once per 30 min. Not yet tested on a phone; battery cost not measured.
- Offline JSON export for lender systems (D55, F29). Passport tab → "Export for lender systems (JSON)" shares `saakshi-<id>.json`: the exact `.saakshi` object plus an unsigned weekly breakdown. BAND passports leave the weeks out.
- Test vectors `valid-v2`, `band-v2`, `expired-v2`, `restored-v2`, `tampered-v2` and `unknown-field-v2` in `shared/test-vectors/`. `expired-v2` is issued 30 days before the others, so it already reads EXPIRED on a real clock. The v1 vectors are unchanged.
- Measurements on an emulator and a Linux host (not a phone): synthetic-data F1, classifier latency, passport time, LLM parse accuracy and speed. See README "Proof" and `ml/REPORT.md`.

### Changed
- Version 0.3.0 (versionCode 2). New passports record `app.ver` 0.3.0.
- The loan guide names the net range for BAND passports.
- The weekly fuel line no longer reads as income minus fuel.
- The JSON export dialog and chooser say JSON.
- The ride suggestion notification follows the app language.
- The Shift tile ends a running shift in any role.
- Payout parsing: one merge rule for regex and LLM results (`shared/earnings/Merge.kt`), used by the notification listener and Parser eval. The LLM answer is used only when the regex is not confident, the LLM answer passes validation, and its amount is in the text while the regex guess's is not. Replaying the recorded emulator run (Qwen2.5-1.5B stand-in) gives regex + LLM 29/30, up from 26/30 and equal to regex alone. Not re-run on a phone.
- A notification that matches a known non-payout phrase (offers, targets, cash to deposit, loan ads, summaries) now skips the LLM. If such a notification also holds a real payout, the rider adds it by hand.
- Removed the `HIGH_SAMPLING_RATE_SENSORS` permission. The services sample at 50 Hz and 25 Hz, under the 200 Hz cap it lifts. Not re-tested on a phone.
- An app bundle keeps every language, so the in-app language picker works from a bundle install.
- Code style: Kotlin is formatted with ktlint and `ml/` is checked with ruff, both in CI. Android lint warnings (40) and Kotlin compiler warnings (7) cleared; four kept on purpose are listed in `rider/lint.xml`. No behaviour change.

### Fixed
- The fuel rate field resets after Delete my data.
- Demo mark on the weekly fuel line.
- Backup errors no longer show a raw reason code.
- Odometer drops steps faster than 150 km/h. Replay distance has a standing-still floor.
- A BAND passport card no longer says "not enough work" for the per-hour rate.
- Coach week counts follow the rolling 13-week window. No-income riders get a tip instead of a 100 % variation. Demo and out-of-period integrity events no longer trigger the GPS tip.
- The loan guide caveat is file-neutral. It used to tell lenders who had already opened the `.saakshi` file to go and check it.
- Shift tile: notification permission no longer blocks a tile start; app language is used below API 33.
- Shift suggestion: a stale Start shift tap rechecks the setting and the role. The suggestion is cleared when turned off, in the Lender role and after Delete my data. It re-registers on app open after a force stop.

### Security
- Passports issued more than a day in the future are INVALID (reason FUTURE).
- Certificate chain dates are judged at the scan or restore time, not at a date the signer picks. A v2 passport that has not expired may fall back to `issuedAt` (VALID, but it does not mark the key verified); a backup may fall back to `createdAt` when it is at most 365 days old and not in the future. v1 passports get no fallback, and an EXPIRED passport never marks its key verified.
- Backups use 600,000 PBKDF2 iterations. Older backups made with 210,000 still open.
- Restore forces `demo = true` on every row of an unattested backup and on rows that lack the demo column. Demo is forced after decoding, so a crafted file cannot clear it.
- Restore refuses rows that miss a required column and validates enum columns.
- Restored rows keep their provenance (the signer subject as `origin`, DB v5). Scoring counts weeks from another key as restored, and the passport says so.
- Restore clips incoming shifts to time no stored shift covers, and dedupes payouts, integrity events and consents, so a backup cannot double count work.
- The passphrase is asked after the file is picked, so no secret crosses activities or lands in saved state. An empty file is deleted on cancel or failure. Backup files have a size cap and backup is off during a shift.
- Delete my data and backup save or restore share one lock.
- The verifier accepts only 7, 30 or 90-day validity, fuel rates of 1 to 10,000 paise and bands from the fixed table. Unknown v2 fields are INVALID.
- An EXPIRED verdict keeps the key state, and the result and PDF say when the key is unproven.

## [0.2.0] - 2026-12-19

### Added
- One app with three roles: Rider, Lender and Tester (D39). Saakshi Check and Payout Sim merged into the rider app. Switching role asks for the screen lock.
- First-run onboarding: language, location, notifications, notification access, microphone, keep running.
- Lender PDF report (A4) of a verification for the loan file.
- Lender check history: the newest 200 checks, encrypted on the phone (DB v3, F16).
- Optional app lock that survives process death.
- Fake location tool in the Tester role for the spoof test (F17).
- Location-off warning on the Shift tab (F18).
- Earnings chart of the last 13 IST weeks (F19).
- Monospace design system, floating tab bar, passport card and verdict animations, landscape layout.
- Adaptive launcher icons.
- Moto g32 numbers in the README: classifier latency, passport and verification times, an app-only battery estimate.

### Fixed
- Check opens shared `.saakshi` files on a phone (Moto g32, Android 13). HUD no longer covers buttons. Tamil tab labels fit.
- Tamil and Hindi meaning errors (non-native review, 116 fixes).
- Many wording and flow fixes from phone re-tests: lender wording, scanner cancel, readable history, dark-mode contrast, dates in the app language.

## [0.1.0] - 2026-12-16

First working build, written from 16 Dec 2026.

### Added
- Gradle project: `shared` (pure Kotlin) and the rider app, `dev`, `demo` and `prod` flavours, CI. `demo` and `prod` have no INTERNET permission.
- Sensor logger with CSV export for training.
- Scoring, signing gate, IST weeks, smoother, segmenter and integrity monitor, with unit tests.
- Payout regex parser, voice intents, replay CSV, resampler, windower and heuristic classifier.
- Passport: canonical JSON, Keystore signing, QR and `.saakshi` file codec, verifier with key attestation, CA chain rules and RootOfTrust.
- Rider app: shift witness service, payout capture, earnings ledger, passport issuing, settings, replay.
- LiteRT-LM payout parser for regex misses, with an on-device parser eval.
- Voice questions: push-to-talk speech-to-text (sherpa-onnx), rule-based answers, offline TTS.
- Telemetry HUD with a force-CPU toggle.
- On-device passport explanation (F11), consent log (F14), statement PDF import (F13).
- ML pipeline: GBT baseline, 1D-CNN, LiteRT export, evaluation, synthetic dataset.

[0.4.0]: https://github.com/Dijo-404/saakshi/releases/tag/v0.4.0
[0.3.1]: https://github.com/Dijo-404/saakshi/releases/tag/v0.3.1
[0.3.0]: https://github.com/Dijo-404/saakshi/releases/tag/v0.3.0
[0.2.0]: https://github.com/Dijo-404/saakshi/commits/e8c99fe
[0.1.0]: https://github.com/Dijo-404/saakshi/commits/60227b7
