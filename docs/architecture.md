# Saakshi: architecture

## 1. System overview

Everything runs on the phone. One APK holds three roles (D39); each box below is a class or package in `rider` or `shared`.

```mermaid
flowchart TB
    subgraph RIDER["Saakshi app, Rider role (all on-device)"]
        direction TB
        subgraph SHIFT["ShiftService (foreground, type=location)"]
            SENS["SensorManager: accel + gyro at 25 Hz, batched (maxReportLatency 10 s)"]
            GPS["LocationManager GPS: every 10 s while VEHICLE, 60 s otherwise"]
            CLS["ActivityClassifier (LiteRT int8, NPU or GPU, CPU fallback): 5 s windows"]
            SEG["ShiftSegmenter: VEHICLE / WALKING / STATIONARY to RIDING / DROP_OFF / WAITING / OFF_SHIFT"]
            INT["IntegrityMonitor: isMock, teleport, speed-vs-motion"]
            SENS --> CLS --> SEG
            GPS --> INT
            GPS --> SEG
        end
        subgraph EARN["PayoutListener (NotificationListenerService)"]
            PARSE["PayoutParser: regex fast path, then LiteRT-LM (Gemma, JSON), validate, pending entry"]
        end
        STORE[("EventStore (Room + SQLCipher): segments, GNSS summary, payouts, integrity events, passports, consents; Lender checks table (D43)")]
        SCORE["ScoringEngine (pure Kotlin, deterministic)"]
        BUILD["PassportBuilder"]
        SIGN["KeystoreSigner (EC P-256, StrongBox if present, attestation chain)"]
        COACH["Coach: loan-readiness tips (D51)"]
        EXPORT["JSON export for lender systems (D55)"]
        VOICE["VoiceAssistant: sherpa-onnx STT (ta/hi/en), IntentRules, EventStore, Android TTS"]
        HUD["TelemetryHUD: latency, tokens/s, CPU %, battery temp, thermal status"]
        REPLAY["ReplayEngine: CSV into the same pipeline, all records demo=true"]
        TILE["Quick Settings Shift tile + Trampoline (D52)"]
        SUGGEST["Shift suggestion: Play services activity transitions (D54)"]
        VAULT["Backup / Restore: .saakshibak (D53)"]
        SEG --> STORE
        INT --> STORE
        PARSE --> STORE
        REPLAY -- "same classifier, segmenter, integrity code" --> CLS
        TILE --> SHIFT
        SUGGEST --> SHIFT
        STORE --> SCORE --> BUILD --> SIGN
        SCORE --> COACH
        STORE --> VOICE
        STORE <--> VAULT
        SIGN --> EXPORT
    end

    subgraph LENDER["Saakshi app, Lender role, Check tab (offline)"]
        direction TB
        SCAN["CameraX + ML Kit barcode, Open file, or paste"]
        VERIFY["decode, canonicalise, ECDSA verify"]
        ATTEST["full file only: attestation chain to Google roots, this package, own signing cert"]
        SHOW["render VALID / UNVERIFIED / EXPIRED / INVALID: income, hours, band, integrity, DEMO watermark"]
        LOAN["Loan affordability guide and PDF report (D50)"]
        HIST[("Recent checks: checks table, newest 200")]
        SCAN --> VERIFY --> ATTEST --> SHOW
        SHOW --> LOAN
        SHOW --> HIST
    end

    subgraph TESTER["Tester tools (dev and demo builds only)"]
        SIM["Payout Sim: posts samples/notifications.json, extra saakshi.sim"]
        MOCK["Fake location: GPS test provider (sim/Mock.kt)"]
    end

    subgraph SHARED["shared module (pure Kotlin, no Android)"]
        SH["Canonical JSON, Payload, Verifier, Scoring, Gate, Segmenter, Smoother, Monitor, RegexParser, Coach, Afford, Backup, Export, Toggle, Suggest"]
    end

    SIGN -- "QR (compact) or .saakshi file (full)" --> SCAN
    SIM -. "notification" .-> EARN
    MOCK -. "mock fixes" .-> GPS
    SHARED -. "used by" .-> RIDER
    SHARED -. "used by" .-> LENDER
```

- **Roles** (`rider/role`): RIDER (RIDE), LENDER (VERIFY), TESTER (all, dev and demo builds only). The Tester role sees both the Rider and Lender screens plus the tools.
- Switching role needs the phone's screen lock (BiometricPrompt); the optional app lock uses the same prompt (D40, D44; flow in `android.md` §1).
- **Payout Sim** (`rider/sim`, Tester role) posts sample payout notifications from `samples/notifications.json` from the app's own package, flagged with the extra `saakshi.sim`. Its Fake location switch feeds a GPS test provider.

### 1.1 Data flow: sensors to passport

```mermaid
flowchart LR
    IMU["Accelerometer + gyroscope"] --> RES["Resampler: 25 Hz"]
    RES --> WIN["Windower: 5 s windows, 2.5 s stride"]
    WIN --> CLS["Classifier: VEHICLE / WALKING / STATIONARY"]
    CLS --> SMO["Smoother: 5-window vote, 30 s minimum span"]
    FIX["GPS fixes"] --> MON["IntegrityMonitor"]
    FIX --> ODO["Odometer: metres between accepted fixes"]
    FIX --> GNSS["GNSS summary per span: median speed, accuracy, fix count"]
    SMO --> GNSS
    ODO --> GNSS
    GNSS --> SEG["Segmenter: RIDING / DROP_OFF / WAITING / OFF_SHIFT"]
    SEG --> DB[("segments")]
    MON --> IDB[("integrity events")]
    NOTE["Payout notification"] --> PAR["RegexParser, LLM fallback"] --> PEND[("pending payout")]
    PEND -- "rider confirms" --> PDB[("confirmed payouts")]
    DB --> SCORE["Scoring: per-week metrics, summary"]
    IDB --> SCORE
    PDB --> SCORE
    SCORE --> GATE{"Signing gate"}
    GATE -- "refused" --> WHY["Reason shown, no passport"]
    GATE -- "passes" --> PAY["Payload v2"] --> SIG["Keystore ECDSA"] --> OUT["QR, .saakshi file, JSON export"]
```

Coordinates exist only in memory: the monitor and the odometer keep the previous fix for the teleport and distance checks, and the pipeline keeps fixes without `lat`/`lon` (rule 4). The code is `rider/shift/Pipeline.kt`; every stage it calls lives in `shared`.

## 2. Decisions (made; change only with a reason recorded here)

| # | Decision | Why | Fallback |
|---|---|---|---|
| D1 | **Kotlin + Jetpack Compose**, minSdk 29 (Android 10), target latest | Fastest native path; Keystore, sensors and services need native APIs | — |
| D2 | ~~**Three modules/apps:** `rider`, `check`, `sim`, plus a `shared` library~~ **Superseded by D39** (one app, `rider` + `shared`) | The verifier must be independent; Payout Sim gives real cross-app notifications | — |
| D3 | **Activity model: our own 1D-CNN, int8 LiteRT** | It's the on-device AI story and we control the classes | A gradient-boosted-trees baseline on handcrafted features (for comparison and as an emergency fallback) |
| D4 | **Model classes = VEHICLE, WALKING, STATIONARY**; WAITING vs OFF_SHIFT is decided by shift logic, not the model | Waiting and resting look identical to sensors; the context separates them | — |
| D5 | **LLM runtime: LiteRT-LM (Kotlin API) with a small Gemma model** (Gemma 3 1B IT int4 `.litertlm`, or the smallest Gemma 3n if 1B underperforms) | Stable Kotlin API, Google-supported, GPU/NPU backends | Qualcomm Genie (Llama 3.2 1B) as a Final-day stretch on the iQOO 16; regex-only parsing if the LLM fails |
| D6 | **Regex fast path before the LLM** | Most payout texts follow patterns; it saves battery and latency | — |
| D7 | **Speech-to-text: sherpa-onnx (Kotlin)** with Whisper-small Tamil and Hindi int8 packs; English with Whisper-tiny | Ready sherpa-onnx packs with Kotlin config | IndicConformer per-language int8 packs (smaller); typed input if voice fails |
| D8 | **Voice intent: rule-based keyword matching** (ta/hi/en) | Deterministic, instant, no LLM needed for 5 intents | LLM intent as a P2 |
| D9 | **Text-to-speech: Android TextToSpeech** (ta-IN, hi-IN, en-IN), with offline voices downloaded in advance | Zero extra size | Show text if no voice is installed |
| D10 | **Storage: Room + SQLCipher**; money as integer paise, time as epoch ms, durations as integer minutes | No float rounding in signed data | — |
| D11 | **Signing: Android Keystore EC P-256, ECDSA SHA-256, StrongBox if available, with an attestation challenge** | Hardware-backed and non-exportable; attestation proves the key lives in secure hardware inside our app | TEE-backed key when no StrongBox |
| D12 | **QR carries the compact passport; the full passport with the attestation chain goes as a `.saakshi` file** (share sheet / Nearby Share) | The certificate chain doesn't fit a scannable QR | — |
| D13 | **Play Integrity is P2** | Needs Play Console linking and a server to decode verdicts | Our own integrity checks (D14) |
| D14 | **Integrity = isMock + teleport + speed-vs-motion + unwitnessed-earnings flag** | Works on any sideloaded APK, offline | — |
| D15 | **The rider app's core features need no internet.** Models are loaded from a folder the user picks, or from adb push | Strong privacy claim; works offline | The `dev` flavour with INTERNET for model download |
| D16 | **Replay mode with demo tagging** | Judges can't ride; demo data must never pass as real | — |
| D17 | **Kotlin packages and Gradle namespaces are `saakshi.shared`, `saakshi.rider`.** The applicationId stays `in.saakshi.rider`; all flavours use the same applicationId (no suffix). The `saakshi.check` / `saakshi.sim` namespaces and the `in.saakshi.check` / `in.saakshi.payoutsim` applicationIds are **superseded by D39**; `in.saakshi.payoutsim` lives on only as Payout Sim's source id (D42) | `in` is a hard Kotlin keyword; attestation checks `in.saakshi.rider` | — |
| D37 | **F11 explanations are accepted only if every number in the LLM reply appears in the facts given**; otherwise a template explanation is shown | Hard rule 2: the LLM explains, never invents figures | Template explanation |
| D38 | **Statement import uses PdfBox-Android** (Bouncy Castle excluded); parsed rows become PENDING entries, narration text is never stored | Text extraction from bank PDFs, offline | Manual add |
| D39 | **One app with roles** (RIDER, LENDER, TESTER; permissions RIDE, VERIFY, SIMULATE), chosen at first-run setup. The verifier lives in `saakshi.rider.lender`, Payout Sim in `saakshi.rider.sim`, roles in `saakshi.rider.role`. TESTER is offered only when `BuildConfig.TOOLS` (dev, demo), never in prod | One APK to install and sign; each user sees only the screens for their job | — |
| D40 | **Switching role needs the phone's screen lock** (system BiometricPrompt: `BIOMETRIC_STRONG \| DEVICE_CREDENTIAL` on API 30+, device credential on 29). With no screen lock set, switching is refused | A borrowed or unlocked phone can't be flipped into another role without the owner | — |
| D41 | **The verifier trusts its own signing certificate**: an attestation passes only if its app id is this app's package and its cert digest is one of this install's signing certs (read at runtime from PackageManager). No build-time pin | Rider and lender run the same APK, so the lender's own cert is the rider's cert | — |
| D42 | **In-app Payout Sim is flagged by a notification extra**: it posts from the app's own package with `saakshi.sim = true` under fictional channel ids. The listener ignores the app's own notifications unless that flag is set and `BuildConfig.TOOLS`; flagged ones get source `in.saakshi.payoutsim` and `demo = true` | No second app to send cross-app notifications; prod can't feed itself payouts | — |
| D43 | **Lender check history lives apart from rider data**: a `checks` table (DB v3) with time, status, reason, passport ID, weekly income (not for INVALID) and the demo flag, newest 200 (DB v5 adds `restoredWeeks`, D53). Rider **Delete my data** deletes only the rider tables; history has its own **Clear check history** | A lender's record of past checks is not the rider's data, and one person may use both roles on one phone | — |
| D44 | **Optional app lock** (Settings → Lock Saakshi, any role): BiometricPrompt on open and after > 30 s in the background; turning it off needs the lock; it switches itself off if the phone has no screen lock | Someone else holding the phone shouldn't open the ledger or the passport | Off by default |
| D45 | **Tester fake-location tool** (`sim/Mock.kt`, dev and demo only; `ACCESS_MOCK_LOCATION` only in those manifests): a GPS test provider at a fixed public coordinate, once Saakshi is the mock location app | The spoof test (acceptance step 8) takes one tap instead of a third-party app or adb | Any mock-location app |
| D46 | **The Shift tab warns when the phone's location is off**, with a Turn on location button | Without GPS a shift has no speed or fake-location checks, and nothing else tells the rider | — |
| D47 | **Passport payload v2 with expiry**: new passports carry `"v": 2` and `expiresAt` = `issuedAt` + 7, 30 (default) or 90 days, picked on the Passport tab. The verifier keeps v1 exactly as before (same strict field set, the 30-day "issued long ago" warning) and checks v2 against its own strict field set, which allows only those three validities; any other `v` is INVALID (unsupported). Expiry is judged last: a v2 passport whose signature, subject and chain pass but whose `expiresAt` is before the scan is a new status **EXPIRED** (orange), so INVALID always wins; the verdict's reason still carries the key state, so an expired QR from an unproven key says so. An EXPIRED verdict never marks its subject as verified (`Verdict.provesKey`: only VALID with the chain passing at the scan does), so an expired file can't be used to turn later QR-only scans of that key green. `issuedAt` comes from the rider's offline clock, so any passport (v1 or v2) whose `issuedAt` is more than 1 day (`Verifier.SKEW_MS`) after the scan time is INVALID with reason `FUTURE` ("issued after today"), checked after signature, subject and chain; without it a clock set ahead would move the whole validity window into the future. The chain's certificate dates are judged at the scan. `issuedAt` is chosen by the signer, so it is trusted only in one case: when the chain fails at the scan solely because a certificate has expired since, it is judged again at `issuedAt`, and that is accepted only for a v2 passport not yet expired at the scan (so `issuedAt` is at most 90 days back) and not issued in the future. This keeps a short-lived (RKP) intermediate expiring after issue from turning a still-valid passport red, while a leaked attestation key behind an expired intermediate cannot backdate `issuedAt` past the passport's own validity. Such a passport is VALID but does not prove its key (`attestedNow` is false). v1 passports have no expiry, so their chain is always judged at the scan; any other chain failure stays INVALID (chain). Committed vectors are never rewritten (ECDSA is randomised); the generator only writes missing files | A passport is a snapshot of income; a lender needs to know it is recent, and the rider decides how long it may be relied on | v1 passports stay verifiable |
| D48 | **Selective disclosure by fixed income bands**: v2 `disclosure` is FULL or BAND. BAND drops `weeklyIncomeMedianPaise` and `earningsPerActiveHourPaise`, and carries `weeklyIncomeBandPaise` from a fixed table in `shared` (₹/week: < 2,000, 2–3k, 3–4k, 4–5k, 5–6k, 6–8k, 8–10k, 10–15k, ≥ 15,000; min inclusive, max exclusive, open ends omitted). Net income is banded the same way. The verifier accepts only bands from the table. `weeklyFuelMedianPaise` stays in BAND because it equals the fuel of the median distance, which the rate and distance already give, and it is an expense, not income | The rider can prove "enough" without showing exact pay; a fixed table stops a band so narrow that it leaks the figure | FULL |
| D49 | **Shift distance and a rider-set fuel estimate**: `segments.distanceM` (DB v4, `MIGRATE_3_4`, default 0). The pipeline sums haversine metres between consecutive accepted fixes into the span they fall in, skipping fixes worse than 50 m, mock fixes, teleport fixes and any step faster than 150 km/h (the monitor only judges jumps within 5 min); a step shorter than the fix's accuracy is jitter and waits. Coordinates are held only until the next fix (rule 4). Replay logs have no coordinates, so speed × time since the last fix (≤ 60 s, nothing below 0.5 m/s) stands in; sample history uses a fixed 300 m per riding minute (18 km/h). Fuel = distance × the rider's ₹/km rate (Settings, parsed by string to paise, off when empty); scoring adds per-week distance, fuel and net and the passport an `expenses` block | Lenders weigh net income, and fuel is a gig rider's largest cost; a rate the rider sets is honest about being an estimate | No expenses block |
| D50 | **Loan affordability guide on the lender result, never signed** (`shared/loan/Afford.kt`, `lender/Loan.kt`): max EMI = monthly income × band share (A 40 %, B 30 %, C 20 %), scaled by witnessed weeks / weeks covered; principal by the exact annuity formula in BigInteger, floored to whole rupees. Takes one weekly income picked by `loanIncome`: a FULL passport gives `expenses.weeklyNetMedianPaise` (net income after fuel) when present, else `summary.weeklyIncomeMedianPaise`; a BAND passport (D48) gives the lower end of `weeklyNetBandPaise` when present, else of `weeklyIncomeBandPaise`, and the lowest band (no lower end) gets no guide with "weekly income below ₹2,000" (or "weekly net income after fuel below ₹2,000" for the net range). The basis line names the source (median income, net income after fuel, lower end of the range, or lower end of the net range after fuel), on screen and in the PDF. Shown for VALID and UNVERIFIED (with a caveat), never INVALID or EXPIRED; PDF at 12 months, 24 % | Lenders get an answer, not just VALID; deterministic and offline (rules in `docs/scoring.md`) | A score or limit inside the signed payload (would let the rider's app decide credit) |
| D51 | **Loan-readiness coach is fixed rules in `shared/coach/Coach.kt`**: from the Score, gate reasons, integrity events, pending count and asOf it returns at most 3 tips, each an enum code plus integer arguments, with READY first whenever the passport would show a lender nothing to fix (growth tips may follow); the rider app owns the words (plurals, three languages). Shown as a "Getting loan-ready" card on the Passport tab (Rider and Tester roles; DEMO label when the score uses demo data), recomputed from the same inputs, score and gate as issuing. The LLM never computes or rewrites tips; `Explain.kt` does not see them. Rules in `scoring.md` → Coach rules | Riders need to know what to do next, and advice about a loan must be deterministic and testable like the score | LLM-written advice (rejected: hard rule 2) |
| D52 | **Quick Settings Shift tile** (`shift/Tile.kt`, `BIND_QUICK_SETTINGS_TILE`): label Shift, subtitle On shift / Off shift; ACTIVE while `ShiftService.running` in any role (a role switch does not end a shift, and the tile then ends it), INACTIVE otherwise, UNAVAILABLE (no subtitle, so the system shows Unavailable) in the Lender role or before rider onboarding is finished when no shift runs (long-press opens the app through `QS_TILE_PREFERENCES`). A tap opens the transparent, no-history `Trampoline` activity with `startActivityAndCollapse` (a `PendingIntent` on API 34+, an `Intent` before), which applies the pure rule `shared/shift/Toggle.kt`: running → end the shift; location permission missing → open the Shift tab, which asks; a missing notification permission does not block (the Shift tab starts the shift whatever the answer, onboarding already asked, and after a permanent denial the tile would otherwise never start a shift); location off → start and open the Shift tab so the D46 warning shows; else start. **The app lock (D44) does not apply**: starting or ending a shift shows no data. On a locked phone the tile asks for the phone's screen lock first (`unlockAndRun`). Settings → Add Shift tile uses `StatusBarManager.requestAddTileService` (API 33+, hidden below). The app calls `requestListeningState` when the shift starts or ends | A rider on a bike shouldn't have to open the app to clock on; the trampoline keeps Android 14+'s rule that a location foreground service starts only from a visible app, so background location is still not needed | Start or end only from the Shift tab (the shift notification only opens the app) |
| D53 | **Encrypted, signed backup of the rider's records** (`shared/backup/Backup.kt`, `.saakshibak`; Settings → Back up / Restore records, roles that ride). Plaintext: canonical JSON `{v, createdAt, tables}` holding every column of every non-provisional segment, every payout (pending, confirmed, rejected), integrity event and consent, without local ids; not passports, keys, settings or the lender check history. Rows are the `@Serializable` Room entities (`rider/data/Rows.kt`). On restore a row must carry every column except nullable ones (left out when null) and the columns added after backups began (`Rows.LATER`: `segments.distanceM` from D49, restored as 0, and `origin`, restored as empty), else the restore is refused as unreadable; a new column must be added to `LATER` with its default. It is signed with the Keystore passport key into a `{p, s, k, chain}` envelope, then encrypted with AES-256-GCM (key from PBKDF2-HMAC-SHA256, 600,000 iterations for new files (OWASP's figure for SHA-256); restore accepts 210,000 (`MIN_ITERATIONS`, the count the first files used) to 5,000,000, so raising the count never strands older backups; 16-byte random salt, 12-byte random IV; header = magic, version, iterations, salt, IV, also the GCM AAD; passphrase ≥ 8 characters, never stored). Restore decrypts, checks the signature, then the key with the passport rules (`Verifier.genuine`: attested chain to a Google root, this package and signing cert, TEE/StrongBox, locked verified boot), with certificate dates judged at restore time. `createdAt` is signer-chosen, so it stands in only when the chain fails at restore time solely because a certificate has expired since, and only when `createdAt` is at most 365 days (`Backup.MAX_AGE_MS`) before the restore; a backup whose `createdAt` is more than 1 day (`Verifier.SKEW_MS`) after the restore is refused (reason `CHAIN`), and so is an older one whose chain fails now. A leaked attestation key behind an expired intermediate thus cannot backdate a backup into looking genuine beyond a year. The file format is unchanged. Delete my data and backup save/restore share one lock (`Graph.records`), so a wipe never lands in the middle of a restore or while a save still uses the key. A failure refuses the restore with the reason; in `TOOLS` builds an unattested key (emulator) is accepted, and the app then sets `demo = true` on every decoded segment, payout and integrity row in Kotlin (`row.copy(demo = true)`, whatever the JSON says), and the screen says so. Incoming rows with an unknown segment kind, payout kind, status or integrity type are refused as unreadable. Incoming ids are always dropped. **Merge**, in one transaction: an incoming segment that overlaps any stored segment (provisional ones too) or an earlier incoming one keeps only its uncovered parts, its distance split by time share with integer cumulative shares (as in scoring), and is skipped when no time is left; integrity events match on (type, time), payouts on (time, amountPaise, kind, sourcePkg) and also on their dedupe key, consents on content. Restoring the same backup twice adds nothing; demo flags and payout status are kept. **Provenance** (Room v5, `MIGRATE_4_5`): segments, payouts and integrity rows have `origin TEXT NOT NULL DEFAULT ''`; a restored row keeps an origin it already had, else gets the backup signer's subject (base64url_nopad(SHA-256(SPKI)).take(16)). Scoring counts `restoredWeeks`, the period weeks where a counted segment or payout has a non-empty origin other than the current key's subject, and a v2 passport then carries `"restored": {"weeks": n, "from": [subjects, sorted, at most 4]}` (absent when n = 0; `passport.md`). The lender result, PDF and Recent checks, and the rider's passport card, say "Includes N weeks restored from a backup made with another key". The new phone has a new key, so passports are issued again with it | A lost or replaced phone must not wipe a rider's record, and a rider must not be able to hand-edit a backup to invent income: the signature and attestation prove the rows came from the genuine app on a real phone. The overlap rule stops one backup, restored twice or next to the shifts the new phone recorded, from counting the same hours twice, and the `restored` field tells a lender which weeks the current key did not witness. Rule 4 holds: the file holds only rows already stored (no coordinates, notification text or audio), is made only when the rider asks, and goes only where the rider saves it | No backup; the record restarts on a new phone. Content-only matching (rejected: an edited or clipped copy of a shift would count twice) |
| D54 | **Shift start suggestion, never automatic start** (`shift/Transitions.kt`, decision in `shared/shift/Suggest.kt`): an opt-in setting (Rider and Tester, off by default) registers Play services Activity Recognition Transition updates for `IN_VEHICLE` and `ON_BICYCLE` ENTER. On ENTER, if the setting is on, the role rides, no shift runs and the last suggestion was ≥ 30 min ago, it posts "Looks like you're riding. Start your shift?" with **Start shift** (starts `ShiftService` from the notification tap; opens the app if location isn't granted) and **Not now**. Re-registered on boot, app update and app open (a force stop drops the updates); removed, and any shown suggestion cleared, when turned off, on switching to Lender, and by Delete my data. The Start shift tap checks the setting and role again. Each wake-up is logged to the telemetry CSV (`wake_vehicle` / `wake_bicycle`, delay in `latency_ms`) | Riders forget to press Start; a silent start would record time the rider didn't choose to share, and the transition API runs on the phone's low-power activity hardware instead of our sensors | Off: manual Start shift. Without Play services the setting is disabled with a note. Battery cost not measured yet |
| D55 | **Offline JSON export for lender systems** (`shared/passport/Export.kt`, Passport tab → "Export for lender systems (JSON)", F29): after a passport is generated, the share sheet gets `saakshi-<id>.json`, canonical JSON `{"schema":"saakshi.income-summary/1","passport":<the exact .saakshi file object>,"weeks":[{"weekStart":"yyyy-MM-dd","earningsPaise","activeMin","daysWorked","distanceM","demo"}],"note":"Only the passport is signed; weeks are an unsigned breakdown from the same records."}`. The weeks are the same score's weekly rows the passport was issued from (IST Mondays of the period, integers only). A BAND passport (D48) leaves `weeks` out entirely: weekly figures would reveal the exact income the rider chose to hide; its `note` then says so ("Only the passport is signed; weekly figures are left out because the rider chose to show a range.") instead of mentioning weeks. The export asks who it is for and is logged in the consent list as `SHARED_JSON`. A lender verifies the `passport` object exactly as a `.saakshi` file (`passport.md` §5) and treats `weeks` as unverified detail. **Account Aggregator / DigiLocker** integration is not built: it needs regulatory onboarding (an AA FIU licence, a DigiLocker partner ID and API keys) and the internet, so it is future work for a separate online flavour, never `demo` or `prod` (hard rule 1) | Lenders' loan systems ingest JSON, not QR codes or PDFs; a file through the share sheet keeps the app offline and the rider in control of where it goes | Signing the weekly rows too (rejected: a second signed format to version and verify, for detail the lender can ask for); an upload API (rejected: needs the internet) |
| D56 | **Work profile is local, not signed** (`shared/model/Work.kt`, `Prefs.work`; onboarding step after the role, Settings → Your kind of work): six profiles map to three capture modes, MOTION, VISITS (same segments; `WAITING` reads "At a job"; in VISITS and PAYOUT_ONLY, still time in a shift that MOTION would call `OFF_SHIFT` is `AT_JOB`: shown as "At a job (not in hours)" and treated as shift time by the anomaly check, but not in `Scoring.ACTIVE`, so the signed active minutes and `unwitnessedWeeks` are the same for every profile and an unsigned setting cannot raise them) and PAYOUT_ONLY (no GPS). The passport payload and test vectors are unchanged, so a lender sees the same fields for every kind of gig work. See `docs/gig-types.md`. |
| D57 | **Anomaly flags, never a refusal** (`shared/integrity/Anomaly.kt`, `docs/anomaly.md`): `BACKDATED` (a payout stored after one dated > 48 h later; row id order stands in for capture time, restored rows and the sample history skipped), `PAYOUT_WITHOUT_SHIFT` (an earning with no on-shift segment in the 12 h before it), `INCOME_JUMP` (a week > 3× the median of ≥ 3 earlier earning weeks). Each keeps its event IDs. Shown on the Passport tab near Generate and in the issued passport's explanation; not signed, not in the gate | Lenders ask why a figure looks off; flagging it to the rider first, with the entries behind it, is honest without blocking real riders whose platforms settle late | Adding the rules to `Gate` (rejected: weekly settlements and manual catch-up entries are normal and would refuse genuine riders); a `recordedAt` column (later: needs a Room migration and a backup column) |

## 3. Components

### 3.1 ShiftService
- Foreground service, `foregroundServiceType="location"`, started by **Start shift** (while the app is visible, so background-location permission is not needed), or by the **Start shift** action on the shift suggestion notification (a user tap, D54).
- Sensors: `TYPE_ACCELEROMETER` and `TYPE_GYROSCOPE` at 40 000 µs (25 Hz), `maxReportLatencyUs = 10_000_000` so the CPU wakes every 10 s, not 25 times a second.
- GPS: `LocationManager.GPS_PROVIDER`; request every 10 s while the last label was VEHICLE, otherwise every 60 s. Store only a per-segment GNSS summary: median speed (km/h), median accuracy (m), fix count, and the distance moved (`distanceM`, D49). No coarse cell. Raw coordinates live in memory only for the teleport check. MOCK_FIX and TELEPORT become integrity events.
- Hold a `PARTIAL_WAKE_LOCK` while a shift or logger session runs (non-wakeup sensors stop when the CPU sleeps).
- `START_NOT_STICKY`; persist the shift state. On the next app open after a kill, record the gap and offer **Resume shift**. Wrap `startForeground` in try/catch.
- A persistent notification shows "Shift on · 3 h 12 m".

### 3.2 ActivityClassifier
- Input: 5 s window (125 samples × 8 channels: ax, ay, az, gx, gy, gz, |a|, |g|), stride 2.5 s.
- Output: softmax over VEHICLE, WALKING, STATIONARY.
- Runtime: LiteRT `CompiledModel` with accelerator preference NPU → GPU → CPU; record which one ran.
- Smoothing: majority vote over the last 5 windows, plus a minimum segment length of 30 s.
- Details: `ml.md`.

### 3.3 ShiftSegmenter (rules, unit-tested)
- **RIDING** = a VEHICLE segment with median GNSS speed ≥ 8 km/h, or with no fix. A VEHICLE segment with median < 8 km/h is RIDING if ≤ 10 min, else OFF_SHIFT.
- **DROP_OFF** = a WALKING segment ≤ 15 min that starts ≤ 3 min after a RIDING ends, or ends ≤ 3 min before a RIDING starts.
- **WAITING** = a STATIONARY segment ≤ 45 min that starts ≤ 45 min after the last RIDING ended and is followed by RIDING within 45 min of its end. While the shift is open, the trailing STATIONARY shows as provisional WAITING.
- **OFF_SHIFT** = everything else.
- A **shift** runs from the first RIDING to the last RIDING of the day, with no gap > 45 min.

`Segmenter.label` (`shared/shift/Segmenter.kt`) labels each smoothed span on its own, looking only at the nearest RIDING span before and after it. There is no state carried from one label to the next, so this is a decision per span, not a state machine:

```mermaid
flowchart TD
    S["Span from the Smoother: motion, start, end, median GNSS speed"] --> V{"VEHICLE?"}
    V -- yes --> VR{"no fix, or speed at least 8 km/h, or span at most 10 min?"}
    VR -- yes --> RIDING["RIDING"]
    VR -- no --> OFF["OFF_SHIFT"]
    V -- no --> W{"WALKING and at most 15 min?"}
    W -- yes --> WD{"starts at most 3 min after the previous RIDING ends, or ends at most 3 min before the next RIDING starts?"}
    WD -- yes --> DROP["DROP_OFF"]
    WD -- no --> OFF
    W -- no --> ST{"STATIONARY, at most 45 min, and starts at most 45 min after the previous RIDING ends?"}
    ST -- no --> OFF
    ST -- yes --> NX{"next RIDING starts at most 45 min after it ends?"}
    NX -- yes --> WAIT["WAITING"]
    NX -- no --> OPEN{"shift still open and this is the last span?"}
    OPEN -- yes --> PROV["WAITING, provisional"]
    OPEN -- no --> OFF
```

### 3.4 PayoutListener and PayoutParser
- `NotificationListenerService` listens to packages in a user-editable allowlist (Settings > Earnings sources). In the `dev` and `demo` flavours the default list holds Payout Sim's source id (`in.saakshi.payoutsim`); in `prod` it is empty. Riders add their delivery apps by picking from installed apps.
- The app's own notifications are ignored, except Payout Sim's (extra `saakshi.sim = true`, only when `BuildConfig.TOOLS`), which get sourcePkg `in.saakshi.payoutsim` (D42).
- Any payout whose sourcePkg is `in.saakshi.payoutsim` is stored with `demo = true`, in every flavour.
- Pipeline: `NFKC(title) + "\n" + NFKC(text)` → **regex fast path** (amount patterns like `₹ 1,234.50`, `Rs.1234`, `INR 1234`; keywords in `shared/src/main/resources/earnings/keywords.json`) → no amount → NONE, no LLM → if confident, build the entry → else **LLM** with a strict prompt (`samples/README.md`); its amount is accepted only if it equals an amount found in the text; a trap skips the LLM, and the merge rule in `samples/README.md` (`shared/earnings/Merge.kt`) never lets the LLM override a confident regex, a trap or a regex guess the text supports → validate (NONE ⇔ amount 0, else 0 < paise ≤ 5,000,000) → **pending** until the rider taps confirm.
- Notification text is never stored; only the parsed fields and the source package are.

### 3.5 IntegrityMonitor
- `Location.isMock()` (API 31+) or `isFromMockProvider()` on every fix → `MOCK_FIX` event, once per episode (a gap > 120 s, twice the slow GPS interval, between mock fixes starts a new one).
- Teleport: only when both fixes have accuracy ≤ 50 m, distance > acc1 + acc2 + 100 m and implied speed > 150 km/h → `TELEPORT` event. Skip the first fix after a gap > 5 min.
- Speed-vs-motion: GNSS speed ≥ 15 km/h for ≥ 2 min while the model says STATIONARY or WALKING, or VEHICLE for ≥ 5 min with GNSS speed < 2 km/h and good accuracy (≤ 20 m) → `MOTION_MISMATCH`. Minutes = floor of the whole mismatch duration, which ends at most 60 s after its last mismatching fix; event time = its start.
- Every integrity event carries a `demo` flag (true during Replay).
- **Hard fail:** any non-demo `MOCK_FIX` in (asOf − 24 h, asOf]. The passport won't sign; the UI says "A fake-location app was active. Turn it off and wait 24 hours." Other events are counted and printed on the passport. Demo events never block; they are counted on demo passports.

### 3.6 ScoringEngine → `scoring.md`
### 3.7 PassportBuilder and KeystoreSigner → `passport.md`

### 3.8 VoiceAssistant
- Push-to-talk button: 16 kHz mono PCM → sherpa-onnx `OfflineRecognizer` (language chosen in settings) → text.
- Intents (keyword sets in ta/hi/en, in `shared/voice/intents.json`): `EARNINGS_TODAY`, `EARNINGS_WEEK`, `EARNINGS_MONTH`, `HOURS_WEEK`, `PASSPORT_STATUS`.
- Answer from the EventStore → template sentence in the same language → TTS.

### 3.9 TelemetryHUD
- Latency per inference (System.nanoTime), tokens/s for LLM calls, process CPU % (`/proc/self/stat` deltas), battery temperature (`ACTION_BATTERY_CHANGED`, `EXTRA_TEMPERATURE`), thermal status (`PowerManager.getCurrentThermalStatus`, `getThermalHeadroom`), and the accelerator in use.
- A toggle forces CPU for a side-by-side comparison.

### 3.10 ReplayEngine
- Reads a CSV in the logger format (`ml.md`) and feeds it through the same classifier, segmenter and integrity code.
- Data time: every timestamp t becomes t − t_last + replayStart, so the ride ends at the moment replay started. Speed (1×–20×) only changes the feed rate.
- The IMU is resampled to 25 Hz by linear interpolation (one implementation in `shared`). `label`, `position` and `vehicle` are ignored; `speed_mps`, `acc_m` and `is_mock` feed the fix path. The teleport check is skipped (no coordinates).
- The sample comes from `ml/data/sample/` (a Gradle assets srcDir; no second copy).
- Settings → Demo → **Load sample history**: 13 weeks of deterministic demo segments and payouts ending yesterday, so the demo passport has a stability band.
- Every record created during replay or sample history (segments, payouts, integrity events) has `demo = true`. A passport containing any demo record carries `"demo": true`, and the verifier shows a large **DEMO DATA** watermark.

## 4. Repository layout

```
rider/              the Saakshi app (in.saakshi.rider): role/, lender/ (verifier), sim/ (Payout Sim), shift/, earnings/, backup/, ...
shared/             pure Kotlin: scoring, segmenter, parser, passport, verifier, backup
shared/test-vectors signed sample passports (valid + tampered)
ml/                 scripts: prepare, train, evaluate, export, synth
ml/data/raw         (gitignored) raw logs
ml/data/sample      small sample for tests and replay (bundled into the rider APK)
samples/            payout notification samples and parser contract
docs/               specs and plans (this file)
README.md, CLAUDE.md, ATTRIBUTION.md at the root
```
