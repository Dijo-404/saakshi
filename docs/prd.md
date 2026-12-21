# Saakshi: product requirements

## 1. Users

| User | Situation | Need | Where they meet Saakshi |
|---|---|---|---|
| **Rider** (primary) | Two-wheeler delivery or ride-hailing worker, 20–38, an Android phone in a holder or pocket, speaks Tamil, Hindi or English, often low literacy in English | Prove income for a loan, a bike EMI, a rental or insurance without a salary slip | Saakshi, Rider role |
| **Verifier** | Credit officer or underwriter at an NBFC, micro-lender or insurer | Trust a borrower's income quickly and cheaply, and spot fraud | Saakshi in the Lender role (same app, Check tab); an API later |

### Rider journey
1. Installs Saakshi and picks a language. Gives location, notification access and microphone permission, with a plain explanation for each.
2. Taps **Start shift** each morning. The phone keeps a quiet record as he works.
3. Payout alerts are read automatically; he confirms each one with a tap.
4. After a few weeks, he taps **Income Passport** and shows the QR to a lender.
5. Any time, he asks out loud how much he has earned.

### Verifier journey
1. Opens Saakshi on their own phone, in the Lender role, and scans the rider's QR (or opens the `.saakshi` file).
2. Sees a green *VALID* or a red *INVALID*, then the weekly income, hours, stability band, integrity flags, period and issue date.
3. Optional: saves the result as a PDF for the loan file.

## 2. Goals and non-goals

**Goals**
1. A tamper-evident, signed record of work and income, produced entirely on the phone.
2. Raw data stays on the phone. Only a signed summary is shared, by the rider's choice.
3. The phone is central: sensors, on-device AI, the secure chip and the camera do the work.
4. A live demo in under 60 seconds, in airplane mode.

**Non-goals for the Cup**
- No credit decisions. Saakshi reports; the lender decides.
- The LLM never computes or decides money. It reads text and explains numbers.
- No scraping of delivery apps or their private APIs. Notifications and user-imported statements only.
- No blockchain or tokens.
- No real money movement.

## 3. Features and priorities

**P0 = must work in the Round 2 demo. P1 = should. P2 = if time allows.**

| ID | Feature | Priority | Done when |
|---|---|---|---|
| F0 | **Sensor logger with labelling** (debug screen) | P0 | All three phones logging labelled sessions from 16 Dec (see `ml.md`) |
| F1 | **Shift witness**: on-device activity model (VEHICLE / WALKING / STATIONARY) plus shift logic (riding, drop-off, waiting, off-shift), with a live timeline | P0 | Macro F1 ≥ 0.85 on held-out sessions; runs as a foreground service |
| F2 | **Earnings capture**: notification listener, then a regex fast path, then the on-device LLM for the rest; the user confirms each entry; manual add | P0 | ≥ 95% correct on `samples/notifications.json`, offline |
| F3 | **Payout Sim** inside the app (Tester role) that posts sample payout notifications | P0 | Judges can test F2 without a delivery job |
| F4 | **Integrity checks**: mock-location flag, teleport check, speed-vs-motion mismatch | P0 | A fake-GPS app makes passport signing refuse, with a clear reason |
| F5 | **Scoring engine** (deterministic, `scoring.md`) | P0 | Unit tests pass; every number traces to source events |
| F6 | **Income Passport**: Keystore-signed, QR (`passport.md`) | P0 | The verifier says VALID; a digit changed in the payload says INVALID |
| F7 | **Lender role** verifier (Check tab: scan QR, open file, paste) | P0 | Works offline; trusts only attestations from this app's own package and signing certificate |
| F8 | **Replay mode**: runs a recorded ride CSV through the same pipeline; data marked DEMO | P0 | Judges see the whole flow without riding; DEMO shows on the passport and in the verifier |
| F9 | **Voice questions** in Tamil, Hindi and English (offline speech-to-text, rule-based intent, Android text-to-speech) | P1 | "How much this week / today / this month / how many hours" answered correctly |
| F10 | **Telemetry HUD** with an accelerator toggle (NPU/GPU vs CPU) | P1 | Shows latency, tokens/s, CPU %, battery temperature, thermal status |
| F11 | **LLM explanation** of the passport in the rider's language | P1 | Cites only numbers passed in; never invents figures. A reply with any number not given is discarded for a template explanation |
| F12 | **Key attestation** check in the verifier (via the full passport file) | P1 | Verifier shows "Key in secure hardware: yes", with the app identity matched |
| F13 | Statement PDF import | P2 | Parses `samples/statement.pdf` into 14 pending entries; narration text is never stored |
| F14 | Consent log (who saw which passport, when) | P2 | Room `consents` table (DB v2); logs QR shown, file shared and JSON exported (F29) with an optional "shared with" note; cleared by Delete my data |
| F15 | Play Integrity verdict | P2 | Needs Play Console setup and a server; skip unless everything else is done. Not built |
| F16 | **Lender check history**: "Recent checks" on the Check tab (time, verdict, passport ID, weekly income, DEMO) | P1 | Built. Newest 200 kept, encrypted; INVALID rows store no income; survives the rider's Delete my data; Settings → Clear check history |
| F17 | **Fake location tool** in Payout Sim (Tester role, dev and demo builds) | P1 | Built. Acceptance step 8 needs no third-party app or adb; the passport refuses with `MOCK_LOCATION_RECENT` |
| F18 | **Location-off warning** on the Shift tab | P1 | Built. With the phone's location off, the tab says speed and fake-location checks can't run and offers Turn on location |
| F19 | **Earnings chart**: net income per IST week for the 13-week passport period | P2 | Built. Demo weeks striped, negative weeks marked, TalkBack summary |
| F20 | **App lock**: fingerprint or screen lock on open and after 30 s in the background | P2 | Built. Settings → Lock Saakshi; turning it off needs the lock |
| F21 | **Passport expiry**: valid for 7, 30 or 90 days; the verifier shows EXPIRED after that | P1 | Built. v2 payload `expiresAt`; "Valid until" on rider and lender screens and the PDF; Recent checks records EXPIRED; v1 passports still verify |
| F22 | **Selective disclosure**: "Show an income range instead of exact figures" on the Passport tab | P1 | Built. BAND passports carry fixed weekly income and net bands and no exact income field; lender and PDF say the rider chose a range |
| F23 | **Fuel cost and net income**: shift distance × a fuel rate the rider sets | P1 | Built. Settings → Fuel cost per km; weekly fuel line on Earnings; lender sees fuel, distance and net weekly income; demo replay and sample history show a fuel line |
| F24 | **Loan affordability guide** on the lender result: largest safe monthly EMI and the loan it repays | P1 | Built. VALID and UNVERIFIED (caveat) only; from net income after fuel when the passport has it, else income; a range passport uses the lower end of its range (the net range after fuel first, and the basis line says which); tenure 6/12/18/24 months, rate in whole percent; in the PDF at 12 months, 24 %; "Guide only: your lending policy decides" |
| F25 | **Loan-readiness coach**: up to 3 rule-based tips on the Passport tab, e.g. "3 more steady weeks and your passport covers the full 13 weeks" | P2 | Built. `Coach.kt` with unit tests per rule, order and cap; "ready to show a lender" first once the passport has nothing to fix; DEMO label on demo data; en/ta/hi; no LLM (D51) |
| F26 | **Quick Settings shift tile**: start or end a shift from the Quick Settings panel | P2 | Built. Shows On shift / Off shift; unavailable in the Lender role or before setup; opens the Shift tab when location permission is missing; Settings → Add Shift tile to Quick Settings on Android 13+ |
| F27 | **Encrypted backup and restore** of the rider's records (`.saakshibak`) | P2 | Built. Settings → Back up records (passphrase twice, ≥ 8 characters, lost passphrase = lost backup) and Restore records (adds N timeline segments, N payouts, N integrity events; skips rows already here and keeps only the uncovered part of a shift that overlaps one already recorded). Signed with the passport key and attested; an edited or non-genuine backup is refused; emulator backups restore only in dev and demo builds, as DEMO. Passports are signed again with the new phone's key, and a passport with restored weeks says "Includes N weeks restored from a backup made with another key" to the rider and the lender (D53) |
| F28 | **Shift start suggestion**: when the phone notices the rider start riding, a notification asks "Start your shift?" (opt-in, Rider and Tester) | P2 | Built (D54). Settings → Suggest starting a shift when I start riding; never starts a shift without the tap; at most once per 30 min; not in the Lender role. Not yet tested on a phone; battery cost not measured |
| F29 | **Offline JSON export for lender systems**: on the Passport tab, after a passport is generated, "Export for lender systems (JSON)" shares `saakshi-<id>.json` through the share sheet | P2 | Built (D55). `{"schema":"saakshi.income-summary/1", "passport": <the exact .saakshi object>, "weeks": [...], "note": ...}`; only the passport is signed; a range (BAND) passport leaves `weeks` out and its `note` says why; logged in "Who saw my passport"; no network |
| F30 | Account Aggregator / DigiLocker integration (send the passport or pull bank statements through India's consent rails) | P2 | Not built: needs regulatory onboarding (an AA FIU licence, a DigiLocker partner ID and API keys) and the internet, so it is future work for a separate online flavour, never `demo` or `prod` (D55) |

## 4. Success metrics (measured and reported in README and deck)

Status as of 20 Dec. Numbers are from the Moto g32 (README "Proof", ml/REPORT.md); the iQOO numbers are still open. The last column, added 20 Dec, is from an emulator (x86_64, android-36) or this Linux host (Intel Core Ultra 9 185H) because no phone was free; those are not phone numbers.

| Metric | Target | Status | Emulator / host (not a phone) |
|---|---|---|---|
| Activity model macro F1 (held-out sessions) | ≥ 0.85 | Not measured: the only model so far is trained on synthetic data | Host, **SYNTHETIC** data only: GBT 1.000, float CNN 1.000, int8 1.000 (`ml/REPORT.md`). Real data: not measured (no real sessions logged yet) |
| Activity model latency per window (int8) | < 10 ms | Synthetic-trained int8 model (40 KB), 20 Dec, 289 windows: CPU median 0.44 ms, p95 0.74 ms; GPU median 2.6 ms, p95 12.7 ms (18 Dec: CPU < 1 ms; GPU median 8 ms over 67 windows). Shipped heuristic: median 14 µs | Emulator, same synthetic int8 model: CPU < 1 ms (35 windows); GPU not available on the emulator |
| Notification parse accuracy (sample set) | ≥ 95% | Regex path ≥ 29/30 in a JVM unit test. Moto g32, 21 Dec, Qwen3-0.6B: LLM path 19/30; regex + LLM 30/30 with the merge rule | Emulator, Parser eval: regex 29/30; LLM path 17/30 with Qwen2.5-1.5B-Instruct q8 (stand-in for Gemma); regex + LLM 29/30 (recomputed from the emulator run with the merge rule; 26/30 before it) |
| LLM decode speed (phone used) | report the measured number | Moto g32, 21 Dec, Qwen3-0.6B on CPU: about 2 tokens/s decode, about 11 tokens/s prefill, median 43.3 s per notification (ml/REPORT.md). The Qwen2.5-1.5B stand-in was killed for low memory on 20 Dec | Host, same model, LiteRT-LM 0.20.1 benchmark, CPU 4 threads: decode 23.7 tokens/s, prefill 207 tokens/s. Emulator CPU: median 11.7 s per notification |
| Passport generation time | < 2 s | 20 Dec: median 286 ms of 5 (283–345 ms), TEE key; 18 Dec: 156 ms | Emulator: median 12 ms of 5, range 10–16 ms (software Keystore) |
| Verification time | < 1 s | 20 Dec: 52 ms for a full `.saakshi` (1 run); 18 Dec: 25–54 ms | Not measured |
| Spoof attempts blocked in testing | 100% of mock-location runs | 1 of 1 run blocked: Moto g32, 18 Dec, in-app Fake location with phone location on (MOCK_LOCATION_RECENT). With phone location off no GPS reaches the app, so nothing can be checked (F18 warns) | Not measured |
| Battery drain during a logged shift | ≤ 3% per hour (measured over ≥ 1 h) | ≈ 1.4 %/h for Saakshi alone (≈ 55 mAh/h of a 3901 mAh battery, GPS 93 % of it): an Android batterystats estimate over 20 min, screen excluded, indoors with no GPS fix. A measured ≥ 1 h drain is still open | Not measurable on an emulator |

During the Moto g32 tests (18–19 Dec) the battery temperature was 31 °C and the thermal status 0 (none). That was not a sustained load test.

## 5. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Reading other apps' notifications raises terms-of-service and privacy concerns | Rider grants access explicitly; only amounts and times are stored; text is discarded after parsing; statement import is the alternative |
| "Isn't this Anchor?" (a 2026 spoof-detection winner) | Spoof detection is one guardrail. The product is income evidence and credit access |
| LLM produces wrong amounts | Regex fast path first; strict JSON validation; the rider confirms every entry; scoring is deterministic |
| Someone fakes work by shaking the phone | Model trained on real riding; motion must agree with GNSS speed; payouts with no witnessed work are flagged on the passport |
| Anyone can sign fake JSON with their own key | Via key attestation (F12), the verifier accepts only keys made by this app's package with its own signing certificate. A lender must install the genuine app; a repackaged app trusts only its own re-signed passports. Without attestation, the verifier says so honestly |
| Background killing on Chinese-OEM Android (incl. OriginOS) | Foreground service plus in-app guidance to allow background activity and autostart (`android.md`) |
| Too little training data | Log from day 1 on three phones in three positions; keep classes coarse; augment with rotations |
| Judges can't ride a bike to test | Replay mode plus Payout Sim (F8, F3) |
| Battery and thermal (HackTracker at the Final) | Sensor batching, GNSS duty-cycling, LLM idle except on new notifications, accelerator use |

## 6. Business model

- **Riders:** free, forever. Their data, their phone.
- **Lenders and insurers:** pay per verified check (target ₹25–50, an assumption to validate in pilot conversations). The comparison is field verification visits and the cost of bad loans.
- **Later:** a lender dashboard and API; insurer risk bands; consent-based sharing that plugs into Account Aggregator-style flows; partnerships with rider unions and e-Shram facilitation centres for distribution.
- **First 100 riders:** our own city through rider groups at dark stores and restaurant clusters, plus one NBFC or microfinance partner for a pilot.

## 7. Evidence

See `sources.md` for links. Key numbers: about 1.2 crore gig workers (Economic Survey 2025-26); over 70% of surveyed delivery drivers without a formal or digital loan; 47% of shocked drivers borrowed from moneylenders (IDinsight 2024); NITI Aayog's recommendation of cash-flow-based lending; KarmaLife's roughly 90% on-time repayment (CGAP).
