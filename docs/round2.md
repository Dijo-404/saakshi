# Round 2: deliverables and checklist

**Deadline: Sun 20 Dec 2026, 23:59 IST.** The team lead (Dijo) submits **five links** from the portal.
**Internal deadline: Sun 20 Dec, 20:00 IST.** Everything uploaded and links tested in an incognito window.

## Scoring (Round 2)

| Criterion | Points | What earns them for Saakshi |
|---|---:|---|
| Technical merit and feasibility | 35 | On-device classifier with a measured F1, an on-device LLM parser, real Keystore signatures, a verifier that rejects tampering, spoof blocking. All shown working, offline |
| Innovation | 20 | Worker-owned income proof built from sensor evidence. No platform cooperation needed |
| Business viability | 20 | A clear payer (lenders, per verified check), the price logic, a path to the first 100 riders and the first lender pilot |
| Phone readiness | 15 | Installs on any Android 10+ phone, a battery/thermal report, works in airplane mode, sensible permissions |
| Presentation (team video) | 10 | 60–120 s, a human story, the live demo, one number, who pays |

## The five links

### 1. Prototype: GitHub Release
- **Link:** `https://github.com/Dijo-404/saakshi/releases/tag/v0.3.0`
- **Contents:** the three files `scripts/release.sh` writes to `dist/` (see `setup.md` §6):
  - `saakshi-round2.apk` (one app: the Rider, Lender and Tester roles, chosen at first-run setup)
  - `models-README.txt` (a copy of `docs/models.txt`: where to get the model files and how to load them)
  - `demo-ride.csv` (the ride for Replay mode, played at 20×; synthetic and labelled so until a real recording exists)
- **Release notes** must include: what works, how to install, the five-minute judge test (copy it from `setup.md`), and known limits (including: Play Protect may block a browser install; fallback `adb install`).
- The APK is signed with our **release key**. The verifier trusts its own signing certificate (`architecture.md` D41), so riders and lenders must both install this same APK. `scripts/release.sh` refuses to fill `dist/` if the signature fails `apksigner`.
- CI (`.github/workflows/ci.yml`) is green on the release commit.
- Test on at least two phones that are not the dev phone.

### 2. Demo video: 2–4 min, unlisted YouTube or Drive ("Anyone with the link")
Screen recording plus a phone camera shot. No slides. Shows the product working end to end:
1. Airplane mode on (show the status bar).
2. Start a shift: ride → walk → wait → ride. The timeline shows RIDING, DROP_OFF, WAITING, RIDING.
3. Payout Sim (Tester role) sends a payout notification. It appears in the ledger, and the rider confirms it.
4. Ask in Tamil: "indha vaaram evvalavu sambadhichen?" The app answers aloud.
5. Generate the Income Passport. Saakshi on a second phone, in the Lender role, checks the `.saakshi` file and scans the QR, and shows *VALID* with income and band.
6. Change a digit in the payload of an exported passport file. The verifier says *INVALID*.
7. Turn on Fake location (Tester role, Settings → Payout Sim; Saakshi chosen as the mock location app). The passport refuses to sign and shows the reason.
8. Show the telemetry HUD: latency, tokens/s, battery temperature, NPU/GPU vs CPU.

### 3. Team video: 60–120 s, unlisted YouTube or Drive
Script in `docs/video.md` (about 3 minutes; cut to the portal's real limit, see its *cut first* rows). The older 60–120 s cut in `pitch.md` is replaced. All three members on camera. Murugan's story, 20 s of the demo, one measured number, who pays, the ask.

### 4. Code repository
- **Link:** `https://github.com/Dijo-404/saakshi` (public)
- The README is in the pitch voice and has a judge quick test. `ATTRIBUTION.md` and `sources.md` are complete.
- No secrets, no keystore files, no raw personal sensor logs (see `.gitignore`).
- The commit history shows work from 16 to 20 Dec, with no bulk dump of old code.

### 5. Pitch deck: Google Slides or PDF ("Anyone with the link")
10 slides. Outline in `pitch.md`. Measured numbers go on slide 7.

## Daily status checklist

- [ ] **16 Dec**: repo skeleton, sensor logger running on all three phones, labelling started
- [ ] **17 Dec**: classifier v0 on-device; scoring engine with unit tests; Keystore signing works
- [ ] **18 Dec**: passport QR plus verifier VALID/INVALID; mock-GPS block; Payout Sim plus parser v0
- [ ] **19 Dec**: LLM parser on-device; voice query; HUD; Replay mode; first full demo run; deck draft
- [ ] **20 Dec**: measurements, release APK, demo video, team video, deck final, **submit by 20:00**

## Status on 19 Dec

- [x] Measurements, partly: Moto g32 classifier latency, passport and verification times, an app-only battery estimate and thermal status (README "Proof")
- [ ] Measurements still open: the iQOO numbers, a measured battery drain over ≥ 1 h, LLM and speech-to-text numbers (models not on a test phone), F1 on real data
- [x] Tamil and Hindi strings reviewed by a non-native reviewer (116 fixes)
- [ ] Native-speaker check of the Tamil and Hindi text
- [x] Added since the plan: Lender check history, app lock, Fake location tool, location-off warning, earnings chart (`prd.md` F16–F20)
- [ ] Play Integrity (F15): not built

## Added on 20 Dec

- [x] Passport v2 with expiry, income ranges, fuel and net income, restored weeks; loan affordability guide; loan-readiness coach; Quick Settings shift tile; encrypted backup and restore; shift start suggestion; JSON export for lender systems (`prd.md` F21–F29, `architecture.md` D47–D55). JVM unit tests in `shared`; some screens checked on an emulator; no phone test recorded yet
- [x] Emulator and host measurements (not a phone; `ml/REPORT.md`, `prd.md` §4)
- [ ] Account Aggregator / DigiLocker (F30): not built, needs regulatory onboarding and the internet

## Final submission check (do this together, 20 Dec)

- [ ] Every link opens in an incognito window without signing in
- [ ] The APK installs on a fresh phone; the judge quick test passes in under 5 minutes
- [ ] The demo video shows airplane mode and the INVALID and spoof-blocked cases
- [ ] The team video is between 60 and 120 s
- [ ] The deck's numbers match the README's measured numbers
- [ ] Portal: all five links pasted and saved; screenshot of the confirmation
