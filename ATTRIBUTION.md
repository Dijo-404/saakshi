# Attribution

Open-source libraries and models used in Saakshi. Add a row in the same commit that adds a dependency. Check each licence before shipping beyond the Cup.

| Component | Used for | Licence (verify on add) | Link |
|---|---|---|---|
| Android Jetpack (Compose, Room, CameraX, Lifecycle) | App framework | Apache 2.0 | https://developer.android.com/jetpack |
| Kotlin, kotlinx-coroutines, kotlinx-serialization | Language and libraries | Apache 2.0 | https://kotlinlang.org |
| SQLCipher for Android | Encrypted database | BSD-style (Community Edition) | https://www.zetetic.net/sqlcipher/ |
| LiteRT (TensorFlow Lite) | Activity model inference | Apache 2.0 | https://ai.google.dev/edge/litert |
| LiteRT-LM | On-device LLM runtime | Apache 2.0 | https://github.com/google-ai-edge/LiteRT-LM |
| Gemma (small instruction-tuned model) | Payout text parsing | Gemma Terms of Use | https://ai.google.dev/gemma/terms |
| Qwen2.5-1.5B-Instruct (LiteRT-LM q8 file) | Stand-in LLM for the emulator and host parser measurements only; not shipped | Apache 2.0 | https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct |
| sherpa-onnx | Offline speech-to-text | Apache 2.0 | https://github.com/k2-fsa/sherpa-onnx |
| Whisper (tiny/small; Tamil and Hindi fine-tunes) | Speech recognition models | MIT (base); check each fine-tune's card | https://huggingface.co/ippocode/indic-asr-onnx |
| AI4Bharat IndicConformer (if used) | Speech recognition (fallback) | Check the model card | https://huggingface.co/ai4bharat |
| ML Kit Barcode Scanning | QR scanning in the verifier | ML Kit Terms | https://developers.google.com/ml-kit |
| PdfBox-Android (Apache PDFBox port; Apache PDFBox 2.0 in unit tests) | Statement PDF text extraction | Apache 2.0 | https://github.com/TomRoush/PdfBox-Android |
| Google Play services Location (Activity Recognition Transition API) | On-device "start riding" detection for the shift suggestion (D54) | Android SDK License (Google APIs) | https://developers.google.com/location-context/activity-recognition |
| ZXing core | QR generation | Apache 2.0 | https://github.com/zxing/zxing |
| JUnit 4 | Unit tests | EPL 1.0 | https://junit.org/junit4/ |
| AndroidX Test (runner, rules, ext-junit; test APK only, not shipped) | Instrumented tests on a real phone | Apache 2.0 | https://developer.android.com/training/testing |
| ktlint and ktlint-gradle (build only, not shipped) | Kotlin formatting check | MIT | https://github.com/pinterest/ktlint, https://github.com/JLLeitschuh/ktlint-gradle |
| PyTorch | Model training | BSD-3-Clause | https://pytorch.org |
| litert-torch (formerly AI Edge Torch), litert-quantizer, ai-edge-litert | PyTorch → LiteRT export, int8 quantisation, export checks | Apache 2.0 | https://github.com/google-ai-edge/litert-torch |
| scikit-learn, LightGBM, NumPy, pandas, Matplotlib | Baseline, data prep, plots | BSD / MIT / PSF-style | — |
| Ruff (CI and local only, not shipped) | Python lint for `ml/` | MIT | https://github.com/astral-sh/ruff |
| React, React DOM | Website (`web/`) UI | MIT | https://react.dev |
| Vite, @vitejs/plugin-react, TypeScript (build only) | Website build and type check | MIT / MIT / Apache 2.0 | https://vite.dev, https://www.typescriptlang.org |
| three.js, @react-three/fiber, @react-three/drei | Website 3D passport card | MIT | https://threejs.org, https://github.com/pmndrs/react-three-fiber, https://github.com/pmndrs/drei |
| Motion (motion/react) | Website demo transitions | MIT | https://motion.dev |
| Lenis | Website smooth scrolling | MIT | https://github.com/darkroomengineering/lenis |
| node-qrcode (`qrcode`) | Website QR rendering | MIT | https://github.com/soldair/node-qrcode |
| Bricolage Grotesque, Atkinson Hyperlegible (via Fontsource) | Website fonts | SIL OFL 1.1 | https://fontsource.org |

Attestation KeyDescription parsing uses a small hand-written DER reader in `shared` (no Bouncy Castle).

All other code in this repository was written by Team Horizon during the iQOO Builders Cup 2026.
