import { lazy, Suspense, useEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import Demo from './components/Demo.tsx'
import Verify from './components/Verify.tsx'

const PassportScene = lazy(() => import('./components/PassportScene.tsx'))

const GH = 'https://github.com/Dijo-404/saakshi'
const APK = `${GH}/releases/latest/download/saakshi-round2.apk`
const RELEASE = `${GH}/releases/tag/v0.4.0`
const CHANGELOG = `${GH}/blob/main/CHANGELOG.md`
const DEMO_VIDEO = 'https://youtu.be/iagZigEDuMk'
const TEAM_VIDEO = 'https://youtu.be/q7eZ4Ut84Bs'
const doc = (p: string) => `${GH}/blob/main/${p}`

function webgl(): boolean {
  try {
    const c = document.createElement('canvas')
    return !!(c.getContext('webgl2') || c.getContext('webgl'))
  } catch {
    return false
  }
}

function PassportFigure() {
  const [qr, setQr] = useState('')
  const [gl] = useState(webgl)
  useEffect(() => {
    fetch('/vectors/demo.qr.txt').then((r) => r.text()).then((t) => setQr(t.trim()))
  }, [])
  const flat = (
    <div className="flat-card" role="img" aria-label="An Income Passport card with a DEMO mark">
      <strong>Income Passport</strong>
      <span>Signed on the worker’s phone.</span>
      <span>Checked by QR, offline.</span>
      <span><span className="run run-demo">DEMO</span> <span className="muted">sample data</span></span>
    </div>
  )
  return (
    <figure>
      <div className="fig">
        {gl && qr ? (
          <div className="scene" role="img" aria-label="A slowly turning Income Passport card with a QR code and a DEMO mark">
            <Suspense fallback={flat}>
              <PassportScene qrText={qr} />
            </Suspense>
          </div>
        ) : (
          flat
        )}
      </div>
      <figcaption className="fig-cap">Fig. 1  An Income Passport card. The QR holds a sample passport, marked DEMO.</figcaption>
    </figure>
  )
}

const PROFILES: [string, string, string][] = [
  ['Delivery', 'MOTION', 'Food, grocery, parcel'],
  ['Ride-hailing', 'MOTION', 'Bike taxi, auto, cab'],
  ['Logistics', 'MOTION', 'Tempo, porter, movers, goods trips'],
  ['Home services', 'VISITS', 'Beauty, cleaning, repairs, electrician and plumber visits'],
  ['Care and domestic', 'VISITS', 'Domestic help, cook, caregiver, nanny'],
  ['Online freelance work', 'PAYOUT_ONLY', 'Remote tasks, design, tutoring, data work'],
]

const DIAGRAM = `┌─ worker’s phone ───────────────┐                ┌─ lender’s phone ───────────────┐
│ sensors + payout alerts        │                │ Saakshi, Lender role           │
│   -> shift timeline            │ QR code or     │   -> check the signature       │
│   -> confirmed payouts         │ .saakshi file  │   -> check the key attestation │
│   -> 13-week score             │ ──────────────>│   -> check the expiry          │
│   -> signed by a Keystore key  │ when the       │   -> show a verdict            │
│                                │ worker shares  │                                │
└────────────────────────────────┘                └────────────────────────────────┘
  raw data stays here               offline        no internet on either side`

const TABS: { id: string; label: string; body: ReactNode }[] = [
  {
    id: 'worker',
    label: 'Worker',
    body: (
      <>
        <pre className="ascii" tabIndex={0} role="img" aria-label="Diagram: the worker’s phone turns sensors and payout alerts into a signed passport and shares it as a QR code or .saakshi file; the lender’s phone checks the signature, key attestation and expiry and shows a verdict. Both phones stay offline.">
          {DIAGRAM}
        </pre>
        <ul className="ast measure">
          <li>
            <strong>The phone witnesses the work.</strong> Batched motion sensors and duty-cycled GPS feed an activity classifier, and a rule-based
            segmenter turns that into a shift timeline: riding, drop-off and waiting. The APK ships a rule-based heuristic classifier. The only
            trained model uses synthetic data and is not in the app.
          </li>
          <li>
            <strong>Payouts are caught and confirmed.</strong> Notifications from apps the worker picks go through a regex parser that reads
            English, Hindi, Hinglish and Tamil. An on-phone language model can fill gaps, but it is an optional model file the APK ships without,
            and it has been checked only on an emulator. The worker confirms each entry, and the notification text is not kept.
          </li>
          <li>
            <strong>The passport is signed.</strong> Plain Kotlin scores 13 weeks of income and hours the same way every time, in paise and
            minutes. An Android Keystore key (EC P-256, ECDSA-SHA256) signs it. It is valid for 7, 30 (default) or 90 days.
          </li>
          <li>
            <strong>The worker shares it</strong> as a QR code or a full <code>.saakshi</code> file, only when they choose.
          </li>
        </ul>
      </>
    ),
  },
  {
    id: 'lender',
    label: 'Lender',
    body: (
      <ul className="ast measure">
        <li>Scan the QR or open the <code>.saakshi</code> file in the Saakshi app, in the Lender role. No internet is needed.</li>
        <li>
          Four verdicts: <span className="run run-ok">VALID</span> <span className="run run-warn">SIGNATURE OK · KEY NOT VERIFIED</span>{' '}
          <span className="run run-exp">EXPIRED</span> <span className="run run-bad">INVALID</span>
        </li>
        <li>
          A QR alone proves the data was not changed. The full <code>.saakshi</code> file also carries the key attestation chain, which proves
          which app made the key. In the Saakshi app on that lender’s phone, the worker’s QR reads green only after that phone has checked the
          full file once. Green needs a real phone: on an emulator the attestation does not chain to Google’s root.
        </li>
        <li>Revocation is not checked offline.</li>
        <li>Recent checks keeps the newest 200, encrypted. Each check can be saved as a PDF report.</li>
      </ul>
    ),
  },
  {
    id: 'privacy',
    label: 'Privacy',
    body: (
      <ul className="ast measure">
        <li>
          The demo and production builds have no INTERNET permission. <code>scripts/manifest.sh</code> checks this in CI on every build. The dev
          build has it, for development only.
        </li>
        <li>No raw coordinates, notification text or audio are stored. Only the signed summary leaves the phone, when the worker shares it.</li>
        <li>
          The language model never decides or computes money. It only fills a fixed schema from notification text and explains numbers it is
          given. Scoring is deterministic code.
        </li>
        <li>No floats in signed data: paise, minutes, epoch ms and per-mille.</li>
        <li>
          Fake GPS is refused: a recent mock location blocks signing with <code>MOCK_LOCATION_RECENT</code>. 1 of 1 manual run was blocked on a
          Moto g32, plus an on-phone test. It needs phone location on, and it does not run for online freelance work.
        </li>
        <li>Replay, sample history and Payout Sim data are always marked DEMO, and the passport and verifier show it.</li>
      </ul>
    ),
  },
]

function Tabs() {
  const [on, setOn] = useState(0)
  const refs = useRef<(HTMLButtonElement | null)[]>([])
  const key = (e: KeyboardEvent) => {
    const d = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0
    if (!d) return
    const n = (on + d + TABS.length) % TABS.length
    setOn(n)
    refs.current[n]?.focus()
  }
  return (
    <div className="tabs">
      <div role="tablist" aria-label="How it works for each side" onKeyDown={key}>
        {TABS.map((t, i) => (
          <button
            key={t.id}
            ref={(el) => {
              refs.current[i] = el
            }}
            role="tab"
            id={`tab-${t.id}`}
            aria-selected={on === i}
            aria-controls={`panel-${t.id}`}
            tabIndex={on === i ? 0 : -1}
            onClick={() => setOn(i)}
          >
            {t.label}
          </button>
        ))}
      </div>
      {TABS.map((t, i) => (
        <div key={t.id} role="tabpanel" id={`panel-${t.id}`} aria-labelledby={`tab-${t.id}`} hidden={on !== i}>
          {t.body}
        </div>
      ))}
    </div>
  )
}

type Row = [what: string, result: string, where: string, caveat: string, measured?: boolean]

const PHONE: Row[] = [
  ['Activity classifier, shipped heuristic', 'Median 14 µs, p95 133 µs (289 windows, replay at 20×)', 'Moto g32, 20 Dec', 'Debug build of v0.3.1 with a timing hook', true],
  ['int8 CNN classifier', 'CPU median 0.44 ms, p95 0.74 ms. GPU median 2.6 ms, p95 12.7 ms (289 windows)', 'Moto g32, 20 Dec', 'Trained on synthetic data, so speed only. Not shipped. No NPU; CPU 6× faster at median', true],
  ['Passport generation (TEE)', 'Median 286 ms of 5 (283–345 ms)', 'Moto g32, 20 Dec', 'v0.3.1 build; v0.4.0 adds only the nesting-depth check and the anomaly and bank checks', true],
  ['Verification, full .saakshi', '52 ms, VALID with DEMO DATA', 'Moto g32, 20 Dec', '1 run', true],
  ['App CPU during replay', 'Median 3–4 %', 'Moto g32, 20 Dec', '', true],
  ['Battery and heat during that run', '13 → 12 % on a 500 mA charger. 30.0 → 33.0 °C, thermal status 0', 'Moto g32, 20 Dec', 'Charging, so no drain figure', true],
  ['Speech to text, English', 'About 2.0 s for 6.6 s of audio (0.30× real time), after a 2.7 s first load. Transcript exact 4 of 4', 'Moto g32', 'Whisper tiny int8 via sherpa-onnx. A LibriSpeech clip fed to the Stt class, not the live mic. Tamil and Hindi not measured. Voice model files are copied by hand; the APK ships with voice off', true],
  ['Fake location refusal', '1 of 1 run blocked (MOCK_LOCATION_RECENT), plus the on-phone MockTest', 'Moto g32, 18 Dec', 'Needs phone location on. Not active for online freelance work', true],
  ['Battery estimate', 'About 55 mAh/h, about 1.4 %/h of 3901 mAh, GPS 93 % of it', 'Moto g32, 18–19 Dec', 'A batterystats estimate over 20 min, screen excluded, indoors with no GPS fix. Not a measured drain, not a sustained load test', true],
  ['Earlier latency run', 'Classifier int8: CPU under 1 ms, GPU median 8 ms, p95 12 ms (67 windows). Passport 156 ms, verification 25–54 ms', 'Moto g32, 18–19 Dec', 'Superseded by the 20 Dec run for latency', true],
  ['On-phone test suite', '13/13 passed in 5.2 s', 'Moto g32, Android 13, 20 Dec', '13 instrumented tests in rider/src/androidTest, run from a computer over adb with a separate test APK. Not part of the installed app and not in CI', true],
  ['Language model payout parse', 'Not measured', 'Moto g32', 'Qwen2.5-1.5B: low-memory kill while loading. Qwen3-0.6B: loaded, no reply in 11 min. Gemma 4 E2B GPU: every call failed (OpenCL work-group error, 0 of 30), now retries the next accelerator; its CPU file crashed LiteRT. Gemma 3 1B int4: access not granted. The APK uses regex only by default'],
]

const HOST: Row[] = [
  ['JVM tests', '352 tests, 0 failures', 'Build host, 20 Dec', 'Host, not a phone'],
  ['Property and fuzz tests', '10,000 random histories recomputed per week. 5,000 JSON trees round-trip. 3,000 single-field changes all INVALID. 14,000 damaged QR and .saakshi texts never crash. 20,000 parser and 20,000 segmenter inputs', 'Build host', 'Found and fixed a crash on deeply nested .saakshi files: nesting deeper than 32 levels is now refused'],
  ['Payout parser, tuned set (30)', 'Regex 29/30 (97 %), handles 80 %. Language model path 17/30. Regex plus language model 29/30 with the merge rule (26/30 before it)', 'Build host, emulator', 'Regex scored on the build host; handles 80 % and the language model path are from the emulator. Regex plus language model recomputed from the recorded emulator replies, not re-run on a phone. 97 % does not carry over to held-out text'],
  ['Payout parser, held-out set (45)', 'Regex 33/45 (73 %), precision 82 %, recall 77 %. Amount right 23/23 detected. NONE kept 10/15', 'Build host', 'Regex plus language model not measured on this set. Written by the same team; 45 texts is small'],
  ['Language model speed', 'Median 11.7 s per notification on emulator CPU. Host LiteRT-LM 0.20.1, 4 CPU threads: decode 23.7 tokens/s, prefill 207 tokens/s', 'Emulator, host', 'Not a phone. Qwen2.5-1.5B-Instruct q8 is a stand-in for the planned Gemma'],
  ['Passport and classifier', 'Passport median 12 ms of 5 (10–16 ms), software Keystore. Classifier CPU under 1 ms (35 windows); GPU not available', 'Emulator x86_64, android-36', 'Not a phone'],
  ['Activity classifier accuracy', 'Held-out macro-F1 1.000 for GBT, float CNN and int8 LiteRT. Heuristic vs speed-only: with GPS 1.000 vs 0.997, without GPS 1.000 vs 0.13', 'Build host', 'Synthetic data only: proves the pipeline runs, says nothing about real rides'],
]

const TARGETS: [string, string][] = [
  ['Classifier F1 ≥ 0.85', 'Not measured on real data'],
  ['Classifier latency < 10 ms', 'Met: heuristic median 14 µs on a Moto g32'],
  ['Parse ≥ 95 % on the sample set', 'Regex 29/30 on the tuned set; 33/45 on the held-out set'],
  ['Passport < 2 s', '286 ms median on a Moto g32'],
  ['Verification < 1 s', '52 ms, 1 run'],
  ['Spoof blocked 100 %', '1 of 1 run'],
  ['Battery ≤ 3 %/h over ≥ 1 h', 'Estimate 1.4 %/h over 20 min only; no 1 h measurement yet'],
]

function ProofTable({ rows, caption }: { rows: Row[]; caption: string }) {
  return (
    <div className="scroll" tabIndex={0} role="region" aria-label={caption}>
      <table>
        <caption className="sr">{caption}</caption>
        <thead>
          <tr>
            <th scope="col">Measure</th>
            <th scope="col">Result</th>
            <th scope="col">Where</th>
            <th scope="col">Caveat</th>
          </tr>
        </thead>
        <tbody>
          {rows.map(([what, result, where, caveat, measured]) => (
            <tr key={what}>
              <th scope="row">{what}</th>
              <td className={measured ? 'ok' : 'val'}>{result}</td>
              <td>{where}</td>
              <td className="muted">{caveat}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

const LENDER: [string, string][] = [
  ['Weekly income and hours', '13 weeks: median weekly income, stability band, weeks covered, work time a week, days worked, earnings per work hour and integrity counts.'],
  ['Income range option', 'The worker can share a range (BAND) instead of exact figures. The lender sees that a range was chosen.'],
  ['Fuel and net income', 'When the worker records a fuel cost, the passport adds fuel, distance and net income a week.'],
  ['Four verdicts', 'Valid, signature OK with the key not verified, expired and invalid, each with a plain reason.'],
  ['Recent checks', 'The newest 200 checks, encrypted on the lender’s phone. Each check can be saved as a PDF report.'],
  ['Loan guide', 'The largest safe EMI over 6, 12, 18 or 24 months. “Guide only: your lending policy decides.”'],
  ['Works offline', 'No internet on either phone, and no partnership with the worker’s platform.'],
]

export default function App() {
  useEffect(() => {
    // 8px fade-in as each module enters; the CSS skips it under reduced motion.
    const io = new IntersectionObserver(
      (es) => es.forEach((e) => e.isIntersecting && (e.target.classList.add('in'), io.unobserve(e.target))),
      { rootMargin: '0px 0px -8% 0px' },
    )
    document.querySelectorAll('.reveal').forEach((el) => io.observe(el))
    return () => io.disconnect()
  }, [])

  return (
    <>
      <a className="skip" href="#main">Skip to content</a>
      <div className="announce">
        <div className="wrap">
          <span>v0.4.0: six kinds of gig work, from delivery to online freelance</span>
          <a href={CHANGELOG}>Read the changelog</a>
        </div>
      </div>

      <header className="top">
        <div className="wrap">
          <a href="#main" className="brand">Saakshi</a>
          <nav aria-label="Sections">
            <ul className="pipes">
              <li><a href="#how">How it works</a></li>
              <li><a href="#demo">Try it</a></li>
              <li><a href="#lenders">For lenders</a></li>
              <li><a href="#proof">Proof</a></li>
              <li><a href={GH}>GitHub</a></li>
            </ul>
          </nav>
          <div className="actions">
            <a className="btn primary" href={APK}>Download APK</a>
            <a className="btn" href="#demo">Try in browser</a>
          </div>
        </div>
      </header>

      <main id="main" className="wrap">
        <section className="intro split" aria-labelledby="title">
          <div className="stack">
            <h1 id="title" className="title">Saakshi: your phone is your payslip.</h1>
            <div className="measure">
              <p>
                Saakshi is an offline Android app. It turns a gig worker’s phone sensors and payout alerts into a signed Income Passport. The
                worker owns it. A lender checks it by scanning a QR, with no internet on either side.
              </p>
              <p>
                Picture Murugan, a delivery rider in Chennai who works ten-hour days. He is an illustrative rider built from the figures below, not
                a real person. When his bike breaks down, the bank asks for a salary slip he has never had. A moneylender gives him the cash in an
                hour. The proof that he works is already in his phone.
              </p>
            </div>
            <div className="row">
              <a className="btn primary" href={APK}>Download APK (about 108 MB)</a>
              <a className="btn" href="#demo">Try it in your browser</a>
            </div>
            <p className="muted measure">
              Android 10 or later, on a phone with a screen lock. Airplane mode can stay on. The APK is the demo build, with the Payout Sim
              bundled. <a href={RELEASE}>Release v0.4.0</a>, 20 Dec 2026. MIT licence.
            </p>
            <div className="reveal">
              <h2 className="h">Why lenders care</h2>
              <ul className="ast measure">
                <li>
                  About 1.2 crore people did gig and platform work in FY25, up from 77 lakh in FY21.{' '}
                  <a href="https://www.pib.gov.in/PressReleasePage.aspx?PRID=2219940&reg=3&lang=1">Economic Survey 2025-26, via PIB</a>
                </li>
                <li>
                  In a survey of 2,547 delivery drivers, over 70 % had never had a formal or digital loan. 39 % faced a money shock averaging
                  ₹61,456, and 47 % of those hit borrowed from moneylenders.{' '}
                  <a href="https://www.idinsight.org/wp-content/uploads/2025/02/DERII-India_-Descriptive-Study-Report.pdf">IDinsight, 2024-25</a>
                </li>
                <li>NITI Aayog (2022) recommends cash-flow-based loans for platform workers.</li>
                <li>
                  KarmaLife reports about 90 % of its loans to gig workers repaid on time, but only through a partnership with each platform
                  (CGAP, “Putting Gig Data to Work”). Saakshi does not need the platform.
                </li>
              </ul>
            </div>
          </div>
          <PassportFigure />
        </section>

        <div className="dots" aria-hidden="true" />

        <section className="profiles reveal" aria-labelledby="profiles-h">
          <h2 id="profiles-h" className="h">Gig work</h2>
          <div className="stack">
            <p className="measure">At setup the worker picks one of six kinds of gig work. Each sets how the phone records work time.</p>
            <div className="scroll" tabIndex={0} role="region" aria-label="Gig work profiles">
              <table>
                <thead>
                  <tr>
                    <th scope="col">Profile</th>
                    <th scope="col">Capture mode</th>
                    <th scope="col">Example</th>
                  </tr>
                </thead>
                <tbody>
                  {PROFILES.map(([name, mode, ex]) => (
                    <tr key={name}>
                      <th scope="row">{name}</th>
                      <td className="mode">{mode}</td>
                      <td>{ex}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <ul className="ast measure">
              <li><strong>MOTION</strong> builds a shift timeline from motion sensors and GPS: riding, drop-off and waiting.</li>
              <li>
                <strong>VISITS</strong> uses the same timeline; still time reads “At a job”. It uses the delivery classifier, which is not trained
                on home or care work.
              </li>
              <li>
                <strong>PAYOUT_ONLY</strong> turns GPS off and counts income from confirmed payouts. Without GPS the mock-location and teleport
                checks cannot run. Income counts only in weeks with recorded work time, so the worker still starts a shift, and Android still asks
                for the location permission. Cash-paid domestic work needs manual entry.
              </li>
            </ul>
            <div className="note measure">
              <p>
                The choice stays on the phone and is not in the signed passport, so a lender sees the same fields for every kind of work. Only
                delivery (MOTION) has been tried on a phone.
              </p>
            </div>
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="how" className="reveal" aria-labelledby="how-h">
          <h2 id="how-h" className="h">How it works</h2>
          <div className="stack">
            <Tabs />
            <figure>
              <div className="shots">
                <img src="/shots/timeline.png" alt="Shift tab with riding, drop-off and waiting segments, each marked DEMO" loading="lazy" width={270} height={600} />
                <img src="/shots/earnings-pending.png" alt="Earnings tab with a pending ₹1,240.50 DEMO payout and a Confirm button" loading="lazy" width={270} height={600} />
                <img src="/shots/passport-qr.png" alt="Passport tab with a QR code marked DEMO" loading="lazy" width={270} height={600} />
                <img src="/shots/lender-key-not-verified.png" alt="Lender check showing yellow SIGNATURE OK, KEY NOT VERIFIED with a DEMO DATA watermark" loading="lazy" width={270} height={600} />
              </div>
              <figcaption className="fig-cap">
                Fig. 2  Shift, Earnings, Passport and Lender check. From an Android emulator (x86_64, android-36), test build, sample data
                marked DEMO, 20 Dec 2026. Not from a phone.
              </figcaption>
            </figure>
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="demo" className="reveal" aria-labelledby="demo-h">
          <h2 id="demo-h" className="h">Try it: the app in MOCK MODE</h2>
          <div className="stack">
            <p className="measure">
              A clone of the Saakshi app, running in this page with the app’s own screens and English, Tamil and Hindi text. Everything in it is
              sample data marked DEMO. There are no sensors, permissions, Keystore or attestation here, and nothing is sent anywhere.
              “Generate Income Passport” signs the app’s sample 13-week score (from its shared test vectors) with a fresh browser key; the rows
              you make on screen are not scored. The Check tab runs the same verifier as the panel below.
            </p>
            <Demo />
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="verify" className="reveal" aria-labelledby="verify-h">
          <h2 id="verify-h" className="h">Verify a passport</h2>
          <div className="stack">
            <p className="measure">
              This is what the Lender role in the app does, run in this page. Nothing you paste leaves it. The browser does not check the key
              attestation chain, so its best result for any passport, even a real phone’s, is yellow KEY NOT VERIFIED. Green needs the Saakshi
              app on a real phone.
            </p>
            <Verify />
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="proof" className="proof reveal" aria-labelledby="proof-h">
          <h2 id="proof-h" className="h">Proof</h2>
          <div className="stack">
            <p className="measure">
              Numbers from <a href={doc('ml/REPORT.md')}>ml/REPORT.md</a> and the <a href={doc('README.md')}>README</a>. Each row says where it was
              measured. The 20 Dec phone run: Moto g32 (Snapdragon 680, Android 13), debug build of v0.3.1 with a timing hook. Results measured on
              the phone are in green.
            </p>
            <h3 className="h">On a phone</h3>
            <ProofTable rows={PHONE} caption="Measured on a Moto g32" />
            <h3 className="h">On the build host and the emulator</h3>
            <ProofTable rows={HOST} caption="Measured on the build host and the Android emulator" />
            <h3 className="h">Targets</h3>
            <div className="scroll" tabIndex={0} role="region" aria-label="Success targets">
              <table>
                <thead>
                  <tr>
                    <th scope="col">Target</th>
                    <th scope="col">Status</th>
                  </tr>
                </thead>
                <tbody>
                  {TARGETS.map(([t, s]) => (
                    <tr key={t}>
                      <th scope="row">{t}</th>
                      <td>{s}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="note measure">
              <h3>Not measured yet</h3>
              <ul className="ast">
                <li>Classifier F1 on real riding data</li>
                <li>Any number on the iQOO phone</li>
                <li>Language model latency and parse quality on a phone</li>
                <li>Tamil and Hindi speech to text</li>
                <li>Regex plus language model on the held-out set</li>
                <li>Battery drain over at least 1 h</li>
                <li>Verification time on the emulator</li>
                <li>Battery cost of the shift-start suggestion</li>
                <li>Anomaly flags and bank SMS matching on a phone</li>
                <li>VISITS and PAYOUT_ONLY on a phone</li>
              </ul>
            </div>
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="new" className="reveal" aria-labelledby="new-h">
          <h2 id="new-h" className="h">
            New in v0.4.0<span className="badge">NEW</span>
          </h2>
          <ul className="ast measure">
            <li>
              <strong>Six kinds of gig work</strong>, each with a capture mode: MOTION, VISITS or PAYOUT_ONLY. A local setting, not signed. Delivery
              stays the default. <a href={doc('docs/gig-types.md')}>docs/gig-types.md</a>
            </li>
            <li>
              <strong>Payout parsing in four languages.</strong> The regex parser reads ride fares, porter trips, job payouts, salary credits,
              transfers and milestones in English, Hindi, Hinglish and Tamil. 30 more fictional samples from five made-up platforms, all parsed by
              regex alone.
            </li>
            <li>
              <strong>Anomaly flags.</strong> BACKDATED: a payout stored after one dated more than 48 h later. PAYOUT_WITHOUT_SHIFT: an earning with
              no on-shift segment in the 12 h before it, skipped for online freelance work. INCOME_JUMP: a week above 3× the median of at least 3
              earlier earning weeks. Shown to the worker with their event IDs; demo rows are flagged too, with their DEMO mark. They never refuse a passport and are not signed, so a lender does
              not see them. Unit-tested only, not checked on a phone.
            </li>
            <li>
              <strong>Bank credit SMS cross-check.</strong> The worker shares or pastes a bank credit SMS; there is no READ_SMS permission. A credit
              matches a confirmed payout on exact amount to the paisa, from the payout day to 3 days after, one to one. Deductions never match, and demo credits only back demo payouts. Only the amount in paise,
              the IST day, the last 4 account digits and a 16-hex SHA-256 prefix of the reference are kept, never the SMS text. Not in the signed
              passport. Tested only on fictional SMS (6 credits, 6 rejects), not on a phone.
            </li>
            <li>
              <strong>Property and fuzz tests</strong> on the build host: 10,000 random histories, 5,000 JSON trees, 3,000 single-field tampers
              (all INVALID), 14,000 damaged inputs (no crash), and 20,000 parser and 20,000 segmenter inputs.
            </li>
            <li>
              <strong>13 on-phone tests</strong> run from a computer over adb with a separate test APK: 13/13 passed on a Moto g32. Not part of
              the app and not in CI. <a href={doc('docs/phone-tests.md')}>docs/phone-tests.md</a>
            </li>
            <li>
              <strong>Baselines</strong>: regex 29/30 on the tuned set vs 33/45 held out; heuristic classifier vs a speed threshold on synthetic
              data. <a href={doc('docs/baseline.md')}>docs/baseline.md</a>
            </li>
            <li>
              <strong>This website</strong>: a mock-mode clone of the app that signs a DEMO passport, and a browser verifier for QR text or a{' '}
              <code>.saakshi</code> file.
            </li>
            <li>
              <strong>Fixed</strong>: the language model parser retries on the next accelerator when GPU or NPU inference fails after loading.
            </li>
            <li>
              <strong>Fixed</strong>: a very deeply nested <code>.saakshi</code> file crashed the verifier. JSON nested deeper than 32 levels is now
              refused.
            </li>
            <li>
              <strong>Changed</strong>: the Rider role is now labelled Worker.
            </li>
          </ul>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="lenders" className="reveal" aria-labelledby="lenders-h">
          <h2 id="lenders-h" className="h">For lenders</h2>
          <div className="stack">
            <div className="scroll" tabIndex={0} role="region" aria-label="What a lender gets">
              <table>
                <thead>
                  <tr>
                    <th scope="col">Feature</th>
                    <th scope="col">What it does</th>
                  </tr>
                </thead>
                <tbody>
                  {LENDER.map(([k, v]) => (
                    <tr key={k}>
                      <th scope="row">{k}</th>
                      <td>{v}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div>
              <h3 className="h">Business model</h3>
              <ul className="ast measure">
                <li>Free for workers, for good.</li>
                <li>
                  Lenders and insurers pay per verified check, with a target of ₹25–50, against the cost of a field verification visit. The price is
                  an assumption to test in pilot talks.
                </li>
                <li>Distribution through rider groups at dark stores and restaurant clusters, plus one NBFC or microfinance pilot.</li>
                <li>Later: a lender dashboard and API, insurer risk bands, AA-style consent flows, rider unions and e-Shram centres.</li>
              </ul>
            </div>
            <blockquote className="measure">
              <p><strong>The honest limits</strong></p>
              <p>
                This page never shows green. It does not check the attestation chain, so its best result for any passport is yellow KEY NOT
                VERIFIED, and everything it signs is DEMO.
              </p>
              <p>
                The activity model is trained on synthetic data and is not shipped; the APK uses a rule-based classifier. The language model has not
                been measured on a phone. The screenshots are from an emulator.
              </p>
              <p>
                Not built: Play Integrity, which needs the Play Console and a server; Account Aggregator and DigiLocker, which need regulatory
                onboarding and internet, and will never be in the demo or production builds.
              </p>
            </blockquote>
          </div>
        </section>
      </main>

      <footer className="foot wrap">
        <div className="dots" aria-hidden="true" />
        <div className="foot-grid">
          <div>
            <h2>Product</h2>
            <ul>
              <li><a href={APK}>Download APK</a></li>
              <li><a href={RELEASE}>Release v0.4.0</a></li>
              <li><a href="#demo">Try in browser</a></li>
              <li><a href="#verify">Verify a passport</a></li>
            </ul>
          </div>
          <div>
            <h2>Docs</h2>
            <ul>
              <li><a href={doc('README.md')}>README</a></li>
              <li><a href={CHANGELOG}>Changelog</a></li>
              <li><a href={doc('docs/passport.md')}>Passport format</a></li>
              <li><a href={doc('ATTRIBUTION.md')}>Attribution</a></li>
            </ul>
          </div>
          <div>
            <h2>Team</h2>
            <ul>
              <li>Dijo S Benelen <span className="muted">lead, ML</span></li>
              <li>Divesh Kumar S <span className="muted">core</span></li>
              <li>Hemhalatha V R <span className="muted">voice, UX, story</span></li>
            </ul>
          </div>
          <div>
            <h2>Cup</h2>
            <ul>
              <li>iQOO Builders Cup 2026</li>
              <li>FinTech and Commerce</li>
              <li><a href={DEMO_VIDEO}>Demo video</a></li>
              <li><a href={TEAM_VIDEO}>Team video</a></li>
            </ul>
          </div>
        </div>
        <ul className="pipes" aria-label="Project links">
          <li><a href={GH}>GitHub</a></li>
          <li><a href={APK}>APK</a></li>
          <li><a href={RELEASE}>Release v0.4.0</a></li>
          <li><a href={DEMO_VIDEO}>Demo video</a></li>
          <li><a href={TEAM_VIDEO}>Team video</a></li>
          <li><a href={doc('LICENSE')}>MIT licence</a></li>
        </ul>
        <p className="copy">
          © 2026 Team Horizon. MIT licence; third-party libraries and models keep their own licences. All code written during the Cup, from 16 Dec
          2026.
        </p>
      </footer>
    </>
  )
}
