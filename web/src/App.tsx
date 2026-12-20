import { lazy, Suspense, useEffect, useState } from 'react'
import Demo from './components/Demo.tsx'
import Verify from './components/Verify.tsx'

const PassportScene = lazy(() => import('./components/PassportScene.tsx'))

const GH = 'https://github.com/Dijo-404/saakshi'
const APK = 'https://github.com/Dijo-404/saakshi/releases/latest'

function webgl(): boolean {
  try {
    const c = document.createElement('canvas')
    return !!(c.getContext('webgl2') || c.getContext('webgl'))
  } catch {
    return false
  }
}

function HeroCard() {
  const [qr, setQr] = useState('')
  const [gl] = useState(webgl)
  useEffect(() => {
    fetch('/vectors/demo.qr.txt').then((r) => r.text()).then((t) => setQr(t.trim()))
  }, [])
  const flat = (
    <div className="flat-card" role="img" aria-label="An Income Passport card with a QR code and a DEMO stamp">
      <strong>Income Passport</strong>
      <span>Signed on the worker’s phone</span>
      <span className="stamp">DEMO</span>
    </div>
  )
  if (!gl || !qr) return flat
  return (
    <div className="scene" role="img" aria-label="A slowly turning Income Passport card with a QR code and a DEMO stamp">
      <Suspense fallback={flat}>
        <PassportScene qrText={qr} />
      </Suspense>
    </div>
  )
}

const PROFILES = [
  { name: 'Delivery', ex: 'Food, grocery, parcel', mode: 'Motion' },
  { name: 'Ride-hailing', ex: 'Bike taxi, auto, cab', mode: 'Motion' },
  { name: 'Logistics', ex: 'Tempo, porter, movers', mode: 'Motion' },
  { name: 'Home services', ex: 'Beauty, cleaning, repairs', mode: 'Visits' },
  { name: 'Care and domestic', ex: 'Cook, caregiver, nanny', mode: 'Visits' },
  { name: 'Freelance and online', ex: 'Design, tutoring, data work', mode: 'Payouts only' },
]

export default function App() {
  return (
    <>
      <a className="skip" href="#main">Skip to content</a>
      <header className="top">
        <a href="#" className="brand" aria-label="Saakshi home">
          <img src="/favicon.svg" alt="" width={28} height={28} />
          Saakshi
        </a>
        <nav aria-label="Sections">
          <a href="#how">How it works</a>
          <a href="#demo">Try it</a>
          <a href="#verify">For lenders</a>
          <a href="#proof">Proof</a>
          <a href={GH}>GitHub</a>
        </nav>
      </header>

      <main id="main">
        <section className="hero">
          <div className="hero-text">
            <h1>Your phone is your payslip.</h1>
            <p className="lede">
              Saakshi is an Android app that turns a gig worker’s phone sensors and payout alerts into a signed Income Passport.
              The worker owns it. A lender checks it by scanning a QR, with no internet on either side.
            </p>
            <div className="row">
              <a className="btn" href="#demo">Try it in your browser</a>
              <a className="btn ghost" href={APK}>Download the APK</a>
            </div>
            <p className="small">Android 10 or later. Free and open source under the MIT licence.</p>
          </div>
          <HeroCard />
        </section>

        <section className="profiles" aria-labelledby="profiles-h">
          <h2 id="profiles-h">Built for gig workers, whatever the gig</h2>
          <ul>
            {PROFILES.map((p) => (
              <li key={p.name}>
                <strong>{p.name}</strong>
                <span>{p.ex}</span>
                <em className={`mode mode-${p.mode.split(' ')[0].toLowerCase()}`}>{p.mode}</em>
              </li>
            ))}
          </ul>
          <p className="small modes">
            <b>Motion</b> builds a timeline from the phone’s sensors. <b>Visits</b> counts time at each job. <b>Payouts only</b> uses no
            location at all and works from payout alerts.
          </p>
        </section>

        <section className="problem" aria-labelledby="problem-h">
          <h2 id="problem-h">The bank wants a salary slip. Gig work does not come with one.</h2>
          <div className="cols">
            <p>
              Picture Murugan, a delivery rider in Chennai (an illustrative worker). He works ten-hour days. When his bike breaks down, the bank
              asks for a salary slip he has never had. A moneylender gives him the cash in an hour, at a rate that eats months of earnings.
            </p>
            <p>
              The proof that he works is already in his pocket. His phone has felt every kilometre, every wait and every payout alert. Saakshi
              turns that into a record a lender can check, and only a signed summary ever leaves the phone.
            </p>
          </div>
          <ul className="facts">
            <li>
              <b>About 1.2 crore</b> people did gig and platform work in FY25.
              <cite>Economic Survey 2025-26</cite>
            </li>
            <li>
              <b>Over 70 %</b> of 2,547 surveyed delivery drivers had never had a formal or digital loan.
              <cite>IDinsight, 2024–25</cite>
            </li>
            <li>
              <b>47 %</b> of those hit by a money shock borrowed from moneylenders.
              <cite>IDinsight, 2024–25</cite>
            </li>
          </ul>
        </section>

        <section id="how" aria-labelledby="how-h">
          <h2 id="how-h">How it works</h2>
          <ol className="how">
            <li>
              <h3>The phone witnesses the work</h3>
              <p>
                Batched motion sensors and duty-cycled GPS feed an activity classifier. A rule-based segmenter turns that into a shift timeline:
                riding, drop-off and waiting.
              </p>
            </li>
            <li>
              <h3>Payouts are caught and confirmed</h3>
              <p>
                Payout notifications from apps the worker picks go through a regex parser, then a small on-phone language model if regex misses.
                The worker confirms each entry, and the notification text is thrown away.
              </p>
            </li>
            <li>
              <h3>The passport is signed, the lender scans</h3>
              <p>
                Plain Kotlin scores 13 weeks of income and hours the same way every time. A key in the phone’s Keystore signs the result. The
                lender’s phone checks the signature, key attestation and expiry, offline.
              </p>
            </li>
          </ol>
          <figure className="shots">
            <img src="/shots/timeline.png" alt="Shift tab with riding, drop-off and waiting segments, each marked DEMO" loading="lazy" width={270} height={600} />
            <img src="/shots/earnings-pending.png" alt="Earnings tab with a pending ₹1,240.50 DEMO payout and a Confirm button" loading="lazy" width={270} height={600} />
            <img src="/shots/passport-qr.png" alt="Passport tab with a QR code marked DEMO" loading="lazy" width={270} height={600} />
            <img src="/shots/lender-key-not-verified.png" alt="Lender check showing yellow SIGNATURE OK, KEY NOT VERIFIED with a DEMO DATA watermark" loading="lazy" width={270} height={600} />
            <figcaption>Screens from the Android app on an emulator, test build, with sample data marked DEMO.</figcaption>
          </figure>
        </section>

        <section id="demo" className="band" aria-labelledby="demo-h">
          <h2 id="demo-h">Try it in your browser, no install</h2>
          <p className="lede">
            A short walk through the app’s demo flow. Everything here is sample data, and the passport it makes is marked DEMO.
          </p>
          <Demo />
        </section>

        <section id="verify" aria-labelledby="verify-h">
          <h2 id="verify-h">For lenders: check a passport</h2>
          <p className="lede">
            This is what the Lender role in the app does. In the app, green means the signature and the key both check out. Yellow means the data
            is unchanged, but the key is not proven yet: this web checker does not check the key attestation chain, so here yellow is the best
            result. Orange means expired. Red means do not trust it.
          </p>
          <Verify />
          <div className="cols lender-notes">
            <p>
              A QR alone proves the data was not changed. The full <code>.saakshi</code> file also carries the key attestation chain, which proves
              the key was made by Saakshi on a real phone. After that, the same worker’s QR reads green.
            </p>
            <p>
              The passport shows weekly income, how steady it has been, weeks covered, work time and integrity counts. A worker can share a range
              instead of exact figures, and the lender sees that a range was chosen. A passport is valid for 7, 30 or 90 days.
            </p>
          </div>
        </section>

        <section className="privacy" aria-labelledby="privacy-h">
          <h2 id="privacy-h">The data stays on the phone. Only the proof leaves.</h2>
          <ul className="rules">
            <li>
              <h3>No internet permission</h3>
              <p>The demo and production builds cannot reach the internet. A script in CI checks the manifest on every build.</p>
            </li>
            <li>
              <h3>Raw data is not stored</h3>
              <p>No raw coordinates, notification text or audio. The signed summary leaves only when the worker shares it.</p>
            </li>
            <li>
              <h3>The AI never handles money</h3>
              <p>The language model only fills a fixed schema from notification text. All scoring is deterministic code, in paise and minutes.</p>
            </li>
            <li>
              <h3>Fake GPS is refused</h3>
              <p>If a mock location was seen recently, the phone will not sign a passport (<code>MOCK_LOCATION_RECENT</code>).</p>
            </li>
          </ul>
        </section>

        <section className="new" aria-labelledby="new-h">
          <h2 id="new-h">New in v0.4.0</h2>
          <ul className="rules">
            <li>
              <h3>Anomaly flags</h3>
              <p>Backdated entries, payouts with no recorded shift and sudden income jumps show as warnings, without blocking the passport.</p>
            </li>
            <li>
              <h3>Bank-matched payouts</h3>
              <p>Bank credit SMS the worker shares are matched to payouts by exact amount within a few days, as a cross-check.</p>
            </li>
            <li>
              <h3>On-phone test suite</h3>
              <p>The app can run its own checks on the device it is installed on.</p>
            </li>
            <li>
              <h3>Property tests</h3>
              <p>Scoring is checked against seeded random work histories, recomputed week by week.</p>
            </li>
          </ul>
        </section>

        <section id="proof" aria-labelledby="proof-h">
          <h2 id="proof-h">Measured, with the caveats</h2>
          <p className="lede">Numbers from the project README. Each table says where it was measured.</p>
          <h3>On a phone: Moto g32 (Snapdragon 680), 18–19 Dec</h3>
          <div className="table">
            <table>
              <tbody>
                <tr><th scope="row">Activity classifier latency per window</th><td>CPU under 1 ms; GPU median 8 ms, p95 12 ms (67 windows). The int8 model is trained on synthetic data, so only the speed means anything.</td></tr>
                <tr><th scope="row">Passport generation / verification</th><td>156 ms / 25–54 ms</td></tr>
                <tr><th scope="row">Spoof test, in-app fake location</th><td>1 of 1 run blocked (<code>MOCK_LOCATION_RECENT</code>)</td></tr>
                <tr><th scope="row">Battery, Saakshi only</th><td>About 55 mAh/h, about 1.4 %/h of 3901 mAh, GPS 93 % of it. A batterystats estimate over 20 min, screen excluded, indoors with no GPS fix. Not a measured drain.</td></tr>
                <tr><th scope="row">Battery temperature / thermal status</th><td>31 °C, status 0</td></tr>
              </tbody>
            </table>
          </div>
          <h3>On an emulator (x86_64, android-36), 20 Dec. Not a phone.</h3>
          <div className="table">
            <table>
              <tbody>
                <tr><th scope="row">Passport generation</th><td>Median 12 ms of 5 (10–16 ms). Software Keystore, not a phone’s secure hardware.</td></tr>
                <tr><th scope="row">Payout parsing, 30 samples</th><td>Regex 29/30; regex plus language model 29/30 with the merge rule. Not re-run on a phone.</td></tr>
                <tr><th scope="row">Language model time per notification</th><td>Median 11.7 s (Qwen2.5-1.5B-Instruct q8 on CPU, a stand-in for the planned Gemma)</td></tr>
              </tbody>
            </table>
          </div>
        </section>
      </main>

      <footer className="foot">
        <div>
          <strong>Team Horizon</strong>
          <p>iQOO Builders Cup 2026, FinTech and Commerce.</p>
        </div>
        <nav aria-label="Project links">
          <a href={GH}>Source on GitHub</a>
          <a href={APK}>Latest APK</a>
          <a href={`${GH}/blob/main/LICENSE`}>MIT licence</a>
        </nav>
      </footer>
    </>
  )
}
