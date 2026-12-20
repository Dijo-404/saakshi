# Saakshi docs

One line per file: what it is for, and who reads it. Diagrams are Mermaid, so GitHub draws them in place.

## Product and pitch
- [prd.md](prd.md): users, goals, features F0–F30 with priority and status, success metrics. For everyone; start here.
- [pitch.md](pitch.md): Round 1 text as submitted, deck outline, an older 60–120 s team video cut (replaced by video.md), judge Q&A. For the pitch and video makers.
- [sources.md](sources.md): where every number in the README, PRD, pitch and deck comes from. For anyone quoting a figure.
- [submission.md](submission.md): the Round 2 submission. For judges.
- [video.md](video.md): the team video script (about 3 minutes; Presentation, 10 points). The demo video shot list is in [round2.md](round2.md) §2. For the video editor.

## How it works
- [architecture.md](architecture.md): system overview, data flow, decisions D1–D17 and D37–D55, components. For developers; read before changing code.
- [scoring.md](scoring.md): exact scoring rules, the signing gate, coach rules, the loan guide, required unit tests. For developers and lenders who want the maths.
- [passport.md](passport.md): payload v1 and v2, canonical JSON, signing, QR and file encodings, the verification algorithm, test vectors, check history. For developers and lender integrators.
- [android.md](android.md): permissions, roles and app lock, services and receivers, sensors and battery, Keystore, storage, flavours, the tile, suggestion and backup flows. For Android developers.
- [ml.md](ml.md): logger format, labelling protocol, data targets, models, export, the pipeline, evaluation. For the ML owner and anyone collecting data.

## Building and shipping
- [setup.md](setup.md): tools, build, model files, signing keys, the release, the judge quick test, CI. For developers and whoever cuts the release.
- [models.txt](models.txt): where to get the optional LLM and speech models and how to load them. Plain text because `scripts/release.sh` ships it as `models-README.txt`. For judges and testers.
- [plan.md](plan.md): team, ownership, timeline, cut list, the Final. For the team.
- [round2.md](round2.md): the five Round 2 links, scoring rubric, status and final checklist. For the team lead.

## Elsewhere in the repo
- [../samples/README.md](../samples/README.md): payout notification samples, the parser contract and the LLM prompt.
- [../ml/README.md](../ml/README.md): commands for the ML pipeline.
- [../ml/REPORT.md](../ml/REPORT.md): the ML report (generated part plus hand-filled measurements).
- [../README.md](../README.md): the project front page with the measured numbers.
