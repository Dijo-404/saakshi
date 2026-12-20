import { lazy, Suspense, useEffect, useLayoutEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { booted, mark } from './boot.ts'
import Catch from './components/Catch.tsx'
import Demo from './components/Demo.tsx'
import Proof, { Badge } from './components/Proof.tsx'
import Readout from './components/Readout.tsx'
import Skel from './components/Skel.tsx'
import { ProblemStrip, ProofStrip } from './components/Stats.tsx'
import Story from './components/Story.tsx'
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

const cardReady = () => mark('card')

function PassportFigure() {
  const [qr, setQr] = useState('')
  // Falls back to the flat card without WebGL, or when the QR text or the 3D chunk fails to load.
  const [gl, setGl] = useState(webgl)
  useEffect(() => {
    if (!gl) return mark('card', 'flat')
    fetch('/vectors/demo.qr.txt')
      .then((r) => (r.ok ? r.text() : Promise.reject(r.status)))
      .then((t) => setQr(t.trim()))
      .catch(() => setGl(false))
  }, [gl])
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
      <div className="fig bp">
        {gl ? (
          <div className="scene" role="img" aria-label="A slowly turning Income Passport card with a QR code and a DEMO mark">
            {qr ? (
              <Catch fallback={null} onError={() => setGl(false)}>
                <Suspense fallback={<Skel art="card" label="Loading the passport card" />}>
                  <PassportScene qrText={qr} onReady={cardReady} />
                </Suspense>
              </Catch>
            ) : (
              <Skel art="card" label="Loading the passport card" />
            )}
          </div>
        ) : (
          flat
        )}
      </div>
      <figcaption className="fig-cap">FIG. 01 · An Income Passport card.{gl ? ' The QR holds a sample passport, marked DEMO.' : ' Sample data, marked DEMO.'}</figcaption>
    </figure>
  )
}

// docs/gig-types.md: the passport has the same fields for every profile; only the integrity checks behind it differ.
const SEES = {
  MOTION: 'Same fields. Mock-location, teleport and motion checks run',
  VISITS: 'Same fields and the same checks as MOTION',
  PAYOUT_ONLY: 'Same fields. No mock-location or teleport checks: GPS is off',
}
const PROFILES: [string, keyof typeof SEES, string, boolean][] = [
  ['Delivery', 'MOTION', 'Food, grocery, parcel', true],
  ['Ride-hailing', 'MOTION', 'Bike taxi, auto, cab', false],
  ['Logistics', 'MOTION', 'Tempo, porter, movers, goods trips', false],
  ['Home services', 'VISITS', 'Beauty, cleaning, repairs, electrician and plumber visits', false],
  ['Care and domestic', 'VISITS', 'Domestic help, cook, caregiver, nanny', false],
  ['Online freelance work', 'PAYOUT_ONLY', 'Remote tasks, design, tutoring, data work', false],
]

const TABS: { id: string; label: string; body: ReactNode }[] = [
  {
    id: 'worker',
    label: 'Worker',
    body: <Story />,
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
  const box = useRef<HTMLDivElement>(null)
  const ind = useRef<HTMLSpanElement>(null)

  // One reversed block slides (transform only) to the selected tab; it inverts the label under it, so the text stays legible mid-slide.
  useLayoutEffect(() => {
    const b = refs.current[on]!
    const place = () => {
      ind.current!.style.height = `${b.offsetHeight}px`
      ind.current!.style.transform = `translate(${b.offsetLeft}px, ${b.offsetTop}px) scaleX(${b.offsetWidth})`
    }
    place()
    const ro = new ResizeObserver(place)
    ro.observe(b.parentElement!)
    // Turned on after the first placement, so the block does not slide in from the corner on load.
    requestAnimationFrame(() => box.current?.classList.add('ready'))
    return () => ro.disconnect()
  }, [on])

  const key = (e: KeyboardEvent) => {
    const d = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0
    if (!d) return
    const n = (on + d + TABS.length) % TABS.length
    setOn(n)
    refs.current[n]?.focus()
  }
  return (
    <div className="tabs" ref={box}>
      <div role="tablist" aria-label="How it works for each side" onKeyDown={key}>
        <span className="tab-ind" ref={ind} aria-hidden="true" />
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

const LENDER: [string, string][] = [
  ['Weekly income and hours', '13 weeks: median weekly income, stability band, weeks covered, work time a week, days worked, earnings per work hour and integrity counts.'],
  ['Income range option', 'The worker can share a range (BAND) instead of exact figures. The lender sees that a range was chosen.'],
  ['Fuel and net income', 'When the worker records a fuel cost, the passport adds fuel, distance and net income a week.'],
  ['Four verdicts', 'Valid, signature OK with the key not verified, expired and invalid, each with a plain reason.'],
  ['Recent checks', 'The newest 200 checks, encrypted on the lender’s phone. Each check can be saved as a PDF report.'],
  ['Loan guide', 'The largest safe EMI over 6, 12, 18 or 24 months. “Guide only: your lending policy decides.”'],
  ['Works offline', 'No internet on either phone, and no partnership with the worker’s platform.'],
]

const H = ({ n, id, children }: { n: string; id: string; children: ReactNode }) => (
  <h2 id={id} className="h">
    <span className="secno" aria-hidden="true">
      [{n}]
    </span>
    {children}
  </h2>
)

const Arrow = ({ to }: { to: 'down' | 'right' }) => (
  <span className={`arr arr-${to}`} aria-hidden="true">
    <i>{to === 'down' ? '↓' : '→'}</i>
  </span>
)

export default function App() {
  useEffect(() => {
    mark('page')
    // Each module fades and slides 8px in as it enters, once the boot screen has gone; its count-ups, icons, bars and borders key off .in.
    // The CSS shows everything at once under reduced motion.
    const io = new IntersectionObserver(
      (es) => es.forEach((e) => e.isIntersecting && (e.target.classList.add('in'), io.unobserve(e.target))),
      { rootMargin: '0px 0px -8% 0px' },
    )
    booted.then(() => document.querySelectorAll('.reveal').forEach((el) => io.observe(el)))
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
            <a className="btn primary" href={APK}>
              Download APK
              <Arrow to="down" />
            </a>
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
              <a className="btn primary" href={APK}>
                Download APK (about 108 MB)
                <Arrow to="down" />
              </a>
              <a className="btn" href="#demo">
                Try it in your browser
                <Arrow to="right" />
              </a>
            </div>
            <p className="muted measure">
              Android 10 or later, on a phone with a screen lock. Airplane mode can stay on. The APK is the demo build, with the Payout Sim
              bundled. <a href={RELEASE}>Release v0.4.0</a>, 20 Dec 2026. MIT licence.
            </p>
            <Readout />
          </div>
          <PassportFigure />
        </section>

        <ProofStrip />

        <div className="dots" aria-hidden="true" />

        <section id="why" className="reveal" aria-labelledby="why-h">
          <H n="01" id="why-h">Why lenders care</H>
          <div className="stack">
            <ProblemStrip />
            <ul className="ast measure">
              <li>NITI Aayog (2022) recommends cash-flow-based loans for platform workers.</li>
              <li>
                KarmaLife reports about 90 % of its loans to gig workers repaid on time, but only through a partnership with each platform
                (CGAP, “Putting Gig Data to Work”). Saakshi does not need the platform.
              </li>
            </ul>
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section className="profiles reveal" aria-labelledby="profiles-h">
          <H n="02" id="profiles-h">Gig work</H>
          <div className="stack">
            <p className="measure">At setup the worker picks one of six kinds of gig work. Each sets how the phone records work time.</p>
            <div className="scroll" tabIndex={0} role="region" aria-label="Gig work profiles">
              <table>
                <thead>
                  <tr>
                    <th scope="col">Profile</th>
                    <th scope="col">Capture mode</th>
                    <th scope="col">Example</th>
                    <th scope="col">On a phone</th>
                    <th scope="col">What the lender sees</th>
                  </tr>
                </thead>
                <tbody>
                  {PROFILES.map(([name, mode, ex, tried]) => (
                    <tr key={name}>
                      <th scope="row">{name}</th>
                      <td className="mode">{mode}</td>
                      <td>{ex}</td>
                      <td>{tried ? <Badge s="measured">Tried</Badge> : <Badge s="notyet" />}</td>
                      <td>{SEES[mode]}</td>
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
            <div className="note draw measure">
              <p>
                The choice stays on the phone and is not in the signed passport, so a lender sees the same fields for every kind of work. Only
                delivery (MOTION) has been tried on a phone.
              </p>
            </div>
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="how" className="reveal" aria-labelledby="how-h">
          <H n="03" id="how-h">How it works</H>
          <div className="stack">
            <Tabs />
            <figure>
              <div className="shots bp">
                <img src="/shots/timeline.png" alt="Shift tab with riding, drop-off and waiting segments, each marked DEMO" loading="lazy" width={270} height={600} />
                <img src="/shots/earnings-pending.png" alt="Earnings tab with a pending ₹1,240.50 DEMO payout and a Confirm button" loading="lazy" width={270} height={600} />
                <img src="/shots/passport-qr.png" alt="Passport tab with a QR code marked DEMO" loading="lazy" width={270} height={600} />
                <img src="/shots/lender-key-not-verified.png" alt="Lender check showing yellow SIGNATURE OK, KEY NOT VERIFIED with a DEMO DATA watermark" loading="lazy" width={270} height={600} />
              </div>
              <figcaption className="fig-cap">
                FIG. 03 · Shift, Earnings, Passport and Lender check. From an Android emulator (x86_64, android-36), test build, sample data
                marked DEMO, 20 Dec 2026. Not from a phone.
              </figcaption>
            </figure>
          </div>
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="demo" className="reveal" aria-labelledby="demo-h">
          <H n="04" id="demo-h">Try it: the app in MOCK MODE</H>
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
          <H n="05" id="verify-h">Verify a passport</H>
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
          <H n="06" id="proof-h">Proof</H>
          <Proof doc={doc} />
        </section>

        <div className="dots" aria-hidden="true" />

        <section id="new" className="reveal" aria-labelledby="new-h">
          <H n="07" id="new-h">
            New in v0.4.0<span className="badge">NEW</span>
          </H>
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
          <H n="08" id="lenders-h">For lenders</H>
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
