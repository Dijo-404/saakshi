# Build plan: Round 2 (16–20 Dec 2026) and the Final

## Team and ownership
| Person | Owns | Also helps with |
|---|---|---|
| **Dijo** (lead, ML) | Logger, dataset, activity model, ShiftService, integrity checks, the HUD, ML report; submits the portal links | Demo video recording |
| **Divesh** (core) | Project setup, EventStore, ScoringEngine, Keystore signing, passport + QR, Saakshi Check, Payout Sim, the parser (regex + LLM), release builds | Deck numbers |
| **Hemhalatha** (voice, UX, story) | Compose UI and design, voice assistant, Tamil/Hindi strings, team video, demo video edit, pitch deck | Labelled data collection |

**Everyone logs labelled sensor data every day until Fri noon** (`DATA_AND_ML.md`).

## Deadlines
| When (IST) | What |
|---|---|
| Wed 16 Dec | Shortlisted ✓, build starts |
| Sun 20 Dec, 20:00 | Internal deadline: everything uploaded and tested |
| **Sun 20 Dec, 23:59** | **Portal: five links submitted (`ROUND2.md`)** |
| Tue 22 Dec | Top 15 announced; RSVP 22–23 Dec |
| Sat 26 – Sun 27 Dec | The Final, Bengaluru, 30 hours on the iQOO 16 |

## Day by day

### Wed 16 Dec (evening)
- **Dijo:** logger screen working; installed on all three phones; first labelled sessions.
- **Divesh:** Gradle multi-module skeleton (`app-rider`, `app-verifier`, `tools/payout-sim`, `shared`), flavours (`dev`/`demo`), Room schema, CI build on push.
- **Hemhalatha:** screen designs (Home/timeline, Earnings, Passport, Voice, Settings, Check result); strings files for en/ta/hi.

### Thu 17 Dec
- **Dijo:** `prepare.py` + GBT baseline on the first data; CNN v0 trained and exported; on-device inference in ShiftService; live timeline (rough).
- **Divesh:** ScoringEngine and all the unit tests in `SCORING.md`; canonical JSON; Keystore key with attestation; sign and verify round-trip tests; test vectors.
- **Hemhalatha:** Compose screens wired to fake data; sherpa-onnx STT spike in English and Tamil on a real phone.

### Fri 18 Dec
- **Dijo:** data collection closes at 12:00 → retrain → int8 → ship v1; ShiftSegmenter rules + tests; IntegrityMonitor (mock, teleport, mismatch); signing gate.
- **Divesh:** passport QR + `.saakshi` file; Saakshi Check (scan, verify, render, attestation P1); Payout Sim; NotificationListener + regex parser passing `samples/`.
- **Hemhalatha:** voice: STT → intents → TTS for ta/hi/en; Earnings confirm flow; onboarding with plain permission explanations; "Keep Saakshi running" screen.

### Sat 19 Dec
- **Dijo:** ReplayEngine + `demo-ride.csv`; Telemetry HUD + CPU toggle; battery test (≥ 60 min).
- **Divesh:** LiteRT-LM parser for the non-regex cases; validation against the amounts in the text; integration of everything; release signing set up.
- **Hemhalatha:** UI polish; **first full demo run-through at 18:00 with everyone**; deck draft; team video shoot.
- **Night:** fix only what broke in the run-through.

### Sun 20 Dec
- **Morning:** `ml/REPORT.md` numbers; README numbers; release APKs; judge quick test on a fresh phone.
- **Afternoon:** record the demo video (2–4 min); edit the team video (60–120 s); finish the deck.
- **20:00:** everything uploaded; links tested in incognito.
- **Before 23:59:** Dijo pastes the five links in the portal and screenshots the confirmation.

## Cut list (if behind, drop in this order)
1. Statement PDF import (P2)
2. Consent log (P2)
3. LLM explanation of the passport (P1)
4. Key attestation in the verifier (P1); keep the yellow "key not verified" state
5. Hindi voice (keep Tamil + English)
6. LLM parser (keep the regex path; regex-only still meets the ≥ 95% target, 29/30; say so honestly)

**Never cut:** the classifier + timeline, signing + verifier, the spoof block, Replay, Payout Sim.

## Final (26–27 Dec, iQOO 16)
| Hours | Focus |
|---|---|
| 0–3 | Install on the iQOO 16; benchmark NPU vs GPU vs CPU for the classifier and LLM; fix delegates |
| 3–12 | The best stretch feature: key attestation if not done; a Qualcomm Genie LLM path on the iQOO NPU; the LLM explanation |
| 12–20 | HackTracker hygiene: battery, temperature, frame rate; idle LLM; batched sensors |
| 20–26 | Real-world test ride with the iQOO 16; fix issues |
| 26–30 | Rehearse the 3-min pitch on the phone ×3; record a fallback video; freeze |

## Rules (from the Cup terms)
- All code is written during the Cup window. Use public libraries only, listed in `ATTRIBUTION.md`. **No code from earlier projects** (Paisa Pandi, BotFolio, Knock).
- Don't sign into personal accounts on the loaner iQOO 16. Don't post about the pre-launch phone.
- Don't interfere with HackTracker.
