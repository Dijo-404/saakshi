import type { CSSProperties, ReactNode } from 'react'

// Every figure here is from ml/REPORT.md, the README or the CHANGELOG; each row says where it was measured.
type Status = 'measured' | 'built' | 'notyet' | 'notbuilt'
const LABEL: Record<Status, string> = { measured: 'Measured', built: 'Built', notyet: 'Not yet', notbuilt: 'Not built' }

export const Badge = ({ s, children }: { s: Status; children?: ReactNode }) => <span className={`st st-${s}`}>{children ?? LABEL[s]}</span>

type Row = { what: string; value: string; unit: string; detail: string; where: string; status: Status; caveat: string }

const PHONE: Row[] = [
  { what: 'Activity classifier, shipped heuristic', value: '14', unit: 'µs', detail: 'Median; p95 133 µs. 289 windows, replay at 20×', where: 'Moto g32, 20 Dec', status: 'measured', caveat: 'Debug build of v0.3.1 with a timing hook' },
  { what: 'int8 CNN classifier, CPU', value: '0.44', unit: 'ms', detail: 'Median; p95 0.74 ms. 289 windows', where: 'Moto g32, 20 Dec', status: 'measured', caveat: 'Trained on synthetic data, so speed only. Not shipped' },
  { what: 'int8 CNN classifier, GPU', value: '2.6', unit: 'ms', detail: 'Median; p95 12.7 ms. 289 windows', where: 'Moto g32, 20 Dec', status: 'measured', caveat: 'Same synthetic-trained model, not shipped. No NPU; CPU 6× faster at median' },
  { what: 'Passport generation (TEE)', value: '286', unit: 'ms', detail: 'Median of 5 (283–345 ms)', where: 'Moto g32, 20 Dec', status: 'measured', caveat: 'v0.3.1 build; v0.4.0 adds only the nesting-depth check and the anomaly and bank checks' },
  { what: 'Verification, full .saakshi', value: '52', unit: 'ms', detail: 'VALID with DEMO DATA', where: 'Moto g32, 20 Dec', status: 'measured', caveat: '1 run' },
  { what: 'App CPU during replay', value: '3–4', unit: '%', detail: 'Median', where: 'Moto g32, 20 Dec', status: 'measured', caveat: '' },
  { what: 'Battery and heat during that run', value: '30.0 → 33.0', unit: '°C', detail: 'Thermal status 0. Battery 13 → 12 % on a 500 mA charger', where: 'Moto g32, 20 Dec', status: 'measured', caveat: 'Charging, so no drain figure' },
  { what: 'Speech to text, English', value: '2.0', unit: 's', detail: 'About 2.0 s for 6.6 s of audio (0.30× real time), after a 2.7 s first load. Transcript exact 4 of 4', where: 'Moto g32', status: 'measured', caveat: 'Whisper tiny int8 via sherpa-onnx. A LibriSpeech clip fed to the Stt class, not the live mic. Tamil and Hindi not measured. Voice model files are copied by hand; the APK ships with voice off' },
  { what: 'Fake location refusal', value: '1/1', unit: 'blocked', detail: 'Blocked with MOCK_LOCATION_RECENT, plus the on-phone MockTest', where: 'Moto g32, 18 Dec', status: 'measured', caveat: 'Needs phone location on. Not active for online freelance work' },
  { what: 'Battery estimate', value: '1.4', unit: '%/h', detail: 'About 55 mAh/h of 3901 mAh, GPS 93 % of it', where: 'Moto g32, 18–19 Dec', status: 'measured', caveat: 'A batterystats estimate over 20 min, screen excluded, indoors with no GPS fix. Not a measured drain, not a sustained load test' },
  { what: 'Earlier latency run', value: '156', unit: 'ms', detail: 'Passport. Classifier int8: CPU under 1 ms, GPU median 8 ms, p95 12 ms (67 windows). Verification 25–54 ms', where: 'Moto g32, 18–19 Dec', status: 'measured', caveat: 'Superseded by the 20 Dec run for latency' },
  { what: 'On-phone test suite', value: '13/13', unit: 'passed', detail: 'In 5.2 s', where: 'Moto g32, Android 13, 20 Dec', status: 'measured', caveat: '13 instrumented tests in rider/src/androidTest, run from a computer over adb with a separate test APK. Not part of the installed app and not in CI' },
  { what: 'Language model payout parse', value: '—', unit: '', detail: 'Not measured', where: 'Moto g32', status: 'notyet', caveat: 'Qwen2.5-1.5B: low-memory kill while loading. Qwen3-0.6B: loaded, no reply in 11 min. Gemma 4 E2B GPU: every call failed (OpenCL work-group error, 0 of 30), now retries the next accelerator; its CPU file crashed LiteRT. Gemma 3 1B int4: access not granted. The APK uses regex only by default' },
]

const HOST: Row[] = [
  { what: 'JVM tests', value: '352', unit: 'tests', detail: '0 failures', where: 'Build host, 20 Dec', status: 'measured', caveat: 'Host, not a phone' },
  { what: 'Property and fuzz tests', value: '10,000', unit: 'histories', detail: 'Random histories recomputed per week. 5,000 JSON trees round-trip. 3,000 single-field changes all INVALID. 14,000 damaged QR and .saakshi texts never crash. 20,000 parser and 20,000 segmenter inputs', where: 'Build host', status: 'measured', caveat: 'Found and fixed a crash on deeply nested .saakshi files: nesting deeper than 32 levels is now refused' },
  { what: 'Payout parser, tuned set (30)', value: '29/30', unit: 'correct', detail: 'Regex (97 %), handles 80 %. Language model path 17/30. Regex plus language model 29/30 with the merge rule (26/30 before it)', where: 'Build host, emulator', status: 'measured', caveat: 'Regex scored on the build host; handles 80 % and the language model path are from the emulator. Regex plus language model recomputed from the recorded emulator replies, not re-run on a phone. 97 % does not carry over to held-out text' },
  { what: 'Payout parser, held-out set (45)', value: '33/45', unit: 'correct', detail: 'Regex (73 %), precision 82 %, recall 77 %. Amount right 23/23 detected. NONE kept 10/15', where: 'Build host', status: 'measured', caveat: 'Regex plus language model not measured on this set. Written by the same team; 45 texts is small' },
  { what: 'Language model speed', value: '11.7', unit: 's', detail: 'Median per notification on emulator CPU. Host LiteRT-LM 0.20.1, 4 CPU threads: decode 23.7 tokens/s, prefill 207 tokens/s', where: 'Emulator, host', status: 'measured', caveat: 'Not a phone. Qwen2.5-1.5B-Instruct q8 is a stand-in for the planned Gemma' },
  { what: 'Passport and classifier', value: '12', unit: 'ms', detail: 'Median of 5 (10–16 ms), software Keystore. Classifier CPU under 1 ms (35 windows); GPU not available', where: 'Emulator x86_64, android-36', status: 'measured', caveat: 'Not a phone' },
  { what: 'Activity classifier accuracy', value: '1.000', unit: 'macro-F1', detail: 'Held out, for GBT, float CNN and int8 LiteRT. Heuristic vs speed-only: with GPS 1.000 vs 0.997, without GPS 1.000 vs 0.13', where: 'Build host', status: 'measured', caveat: 'Synthetic data only: proves the pipeline runs, says nothing about real rides' },
]

const TARGETS: [string, Status, string][] = [
  ['Classifier F1 ≥ 0.85', 'notyet', 'Not measured on real data'],
  ['Classifier latency < 10 ms', 'measured', 'Met: heuristic median 14 µs on a Moto g32'],
  ['Parse ≥ 95 % on the sample set', 'measured', 'Regex 29/30 on the tuned set; 33/45 on the held-out set'],
  ['Passport < 2 s', 'measured', '286 ms median on a Moto g32'],
  ['Verification < 1 s', 'measured', '52 ms, 1 run'],
  ['Spoof blocked 100 %', 'measured', '1 of 1 run'],
  ['Battery ≤ 3 %/h over ≥ 1 h', 'notyet', 'Estimate 1.4 %/h over 20 min only; no 1 h measurement yet'],
]

// README "What's real", one row per part.
const REAL: [string, Status, string][] = [
  ['Passport signing and verifier', 'measured', 'Unit-tested and phone-tested. JVM tests cover canonical JSON, scoring, the verifier and every test vector. 13/13 on-phone tests pass on a Moto g32: sign, verify, tamper → INVALID'],
  ['Key attestation (green VALID)', 'built', 'Needs a phone’s hardware attestation. On an emulator the full file reads INVALID, as designed'],
  ['Fake-location refusal', 'measured', '1 of 1 manual run and an on-phone test on a Moto g32, both refused'],
  ['Anomaly flags', 'built', 'Unit-tested fixed rules. They never refuse a passport and are not signed. Not yet checked on a phone'],
  ['Bank credit SMS cross-check', 'built', 'Unit-tested on fictional samples only: not real bank messages, and not on a phone'],
  ['Six kinds of gig work', 'built', 'Unit-tested. Only delivery (MOTION) has been tried on a phone'],
  ['Website, browser demo and verifier', 'built', 'This page. Signs and checks a DEMO passport with WebCrypto; no attestation chain check, so its best result is yellow'],
  ['Parser and classifier baselines', 'measured', 'On the build host: the held-out parser set, and the heuristic against a speed threshold'],
  ['Activity classifier', 'built', 'A rule-based heuristic in the APK. The LiteRT pipeline is built, but the only trained model uses synthetic data, so none is shipped'],
  ['Language model payout parser', 'measured', 'On the emulator only, with a Qwen2.5 stand-in: 17/30. Not measured on a phone. Regex alone handles 29/30'],
  ['Voice (en, ta, hi)', 'measured', 'English on a Moto g32: about 2.0 s for a 6.6 s clip fed to the recogniser, not the live mic. Tamil and Hindi not measured. Needs model files'],
  ['Passport v2: expiry, income range, fuel and net income', 'built', 'Unit-tested and checked on the emulator; v1 passports still verify'],
  ['Loan guide, coach, Recent checks, PDF, JSON export', 'built', 'Checked on the emulator. Coach and loan guide are fixed rules with unit tests; no language model'],
  ['Quick Settings tile, shift-start suggestion, encrypted backup', 'built', 'Checked on the emulator. The suggestion is not yet tested on a phone; its battery cost is not measured'],
  ['Tamil and Hindi text', 'built', 'Reviewed by a non-native speaker. A native-speaker check is still to do'],
  ['Play Integrity', 'notbuilt', 'Needs a Play Console project and a server'],
  ['Account Aggregator, DigiLocker', 'notbuilt', 'Needs regulatory onboarding and the internet, so never in the demo or production builds'],
]

function ProofTable({ rows, caption }: { rows: Row[]; caption: string }) {
  return (
    <div className="scroll" tabIndex={0} role="region" aria-label={caption}>
      <table className="data wide">
        <caption className="sr">{caption}</caption>
        <thead>
          <tr>
            <th scope="col">Measure</th>
            <th scope="col" className="num">Value</th>
            <th scope="col" className="unit">Unit</th>
            <th scope="col">Where</th>
            <th scope="col">Status</th>
            <th scope="col">Caveat</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.what}>
              <th scope="row">
                {r.what}
                <span className="det">{r.detail}</span>
              </th>
              <td className="num">{r.value}</td>
              <td className="unit">{r.unit}</td>
              <td className="where">{r.where}</td>
              <td>
                <Badge s={r.status} />
              </td>
              <td className="muted">{r.caveat}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

function StatusTable({ rows, label, head }: { rows: [string, Status, string][]; label: string; head: [string, string] }) {
  return (
    <div className="scroll" tabIndex={0} role="region" aria-label={label}>
      <table className="data">
        <thead>
          <tr>
            <th scope="col">{head[0]}</th>
            <th scope="col">Status</th>
            <th scope="col">{head[1]}</th>
          </tr>
        </thead>
        <tbody>
          {rows.map(([k, s, d]) => (
            <tr key={k}>
              <th scope="row">{k}</th>
              <td>
                <Badge s={s} />
              </td>
              <td>{d}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

// Classifier time per window on the Moto g32, 20 Dec, in µs; drawn on a log scale from 10 µs to 100 ms.
const LAT: [string, string, number, number][] = [
  ['Heuristic', 'shipped', 14, 133],
  ['int8 CNN, CPU', 'not shipped', 440, 740],
  ['int8 CNN, GPU', 'not shipped', 2600, 12700],
]
const pos = (us: number) => (Math.log10(us) - 1) / 4
const TICKS = ['10 µs', '100 µs', '1 ms', '10 ms', '100 ms']
const fmt = (us: number) => (us < 1000 ? `${us} µs` : `${us / 1000} ms`)
const css = (o: Record<string, number>) => o as CSSProperties

function Latency() {
  return (
    <figure>
      <div className="fig bp scroll" tabIndex={0} role="region" aria-label="Classifier time per window">
        <table className="lat">
          <caption className="sr">Activity classifier time per window on a Moto g32, 20 Dec, 289 windows</caption>
          <thead>
            <tr>
              <th scope="col">Classifier</th>
              <th scope="col">
                <span className="sr">Bar, log scale</span>
              </th>
              <th scope="col" className="num">Median</th>
              <th scope="col" className="num">p95</th>
            </tr>
          </thead>
          <tbody>
            {LAT.map(([name, note, med, p95], i) => (
              <tr key={name}>
                <th scope="row">
                  {name} <span className="muted">{note}</span>
                </th>
                <td className="track" aria-hidden="true">
                  <span className={`bar${note === 'shipped' ? ' ship' : ''}`} style={css({ '--f': pos(med), '--i': i })} />
                  <span className="p95" style={css({ '--x': pos(p95), '--i': i })} />
                  <span className="tgt" />
                </td>
                <td className="num">{fmt(med)}</td>
                <td className="num">{fmt(p95)}</td>
              </tr>
            ))}
          </tbody>
          <tfoot aria-hidden="true">
            <tr>
              <td />
              <td className="axis">
                {TICKS.map((t, i) => (
                  <span key={t} style={css({ '--x': i / 4 })}>
                    {t}
                  </span>
                ))}
              </td>
              <td />
              <td />
            </tr>
          </tfoot>
        </table>
      </div>
      <figcaption className="fig-cap">
        FIG. 04 · Classifier time per window, Moto g32, 20 Dec, 289 windows. Log scale: solid bar is the median, the tick is p95, the dashed
        line is the 10 ms target. The CNN is trained on synthetic data, so its rows show speed only.
      </figcaption>
    </figure>
  )
}

export default function Proof({ doc }: { doc: (p: string) => string }) {
  return (
    <div className="stack">
      <p className="measure">
        Numbers from <a href={doc('ml/REPORT.md')}>ml/REPORT.md</a> and the <a href={doc('README.md')}>README</a>. Each row says where it was
        measured. The 20 Dec phone run: Moto g32 (Snapdragon 680, Android 13), debug build of v0.3.1 with a timing hook. <Badge s="measured" />{' '}
        means a run gave a number, and the row says where. <Badge s="built" /> means it is in the code and tested, but not measured.{' '}
        <Badge s="notyet" /> and <Badge s="notbuilt" /> mean what they say.
      </p>
      <h3 className="h">What’s real</h3>
      <StatusTable rows={REAL} label="What is real: status of each part" head={['Part', 'Detail']} />
      <h3 className="h">On a phone</h3>
      <ProofTable rows={PHONE} caption="Measured on a Moto g32" />
      <Latency />
      <h3 className="h">On the build host and the emulator</h3>
      <ProofTable rows={HOST} caption="Measured on the build host and the Android emulator" />
      <h3 className="h">Targets</h3>
      <StatusTable rows={TARGETS} label="Success targets" head={['Target', 'Result']} />
      <div className="note draw measure">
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
  )
}
