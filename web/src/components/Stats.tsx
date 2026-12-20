import type { CSSProperties, ReactNode } from 'react'

const v = (o: Record<string, string | number>) => o as CSSProperties

/** A number that counts up from 0 once its section is revealed (CSS @property integer, so no JS timer).
 *  Screen readers get the final text; the counting digits are hidden from them. */
function Count({ to, after = '' }: { to: number; after?: string }) {
  return (
    <>
      <span className="sr">
        {to}
        {after}
      </span>
      <span aria-hidden="true">
        <span className="count" data-d={String(to).length} style={v({ '--to': to })} />
        {after}
      </span>
    </>
  )
}

// Phone and host numbers from the proof tables below (ml/REPORT.md, README).
const PROOF: { n: ReactNode; what: string; where: string }[] = [
  { n: <Count to={286} after=" ms" />, what: 'to sign a passport with the phone’s hardware-backed (TEE) key', where: 'Moto g32, median of 5' },
  { n: <Count to={52} after=" ms" />, what: 'to verify a full .saakshi file', where: 'Moto g32, 1 run' },
  { n: <Count to={13} after="/13" />, what: 'on-phone tests passed', where: 'Moto g32, Android 13, 20 Dec' },
  { n: <Count to={352} />, what: 'JVM tests, 0 failures', where: 'build host, 20 Dec' },
]

export function ProofStrip() {
  return (
    <ul className="stats draw reveal" aria-label="Measured numbers">
      {PROOF.map((s, i) => (
        <li key={s.what} style={v({ '--i': i })}>
          <span className="stat-n">{s.n}</span>
          <span>{s.what}</span>
          <span className="muted">{s.where}</span>
        </li>
      ))}
    </ul>
  )
}

const PIB = 'https://www.pib.gov.in/PressReleasePage.aspx?PRID=2219940&reg=3&lang=1'
const IDI = 'https://www.idinsight.org/wp-content/uploads/2025/02/DERII-India_-Descriptive-Study-Report.pdf'

// 1px line icons on a 32px grid, one path per stroke so each draws in on its own.
const ICONS: Record<string, string[]> = {
  people: ['M16 10.5a4 4 0 1 1-8 0a4 4 0 1 1 8 0', 'M4 26.5c0-4.4 3.6-8 8-8s8 3.6 8 8', 'M20 6.8a4 4 0 0 1 0 7.4', 'M22.5 18.9c3 1 5.5 3.9 5.5 7.6'],
  bank: ['M4 12.5L16 5.5l12 7', 'M4 12.5h24', 'M8.5 15v8', 'M13.5 15v8', 'M18.5 15v8', 'M23.5 15v8', 'M4 26.5h24', 'M5 5l22 22'],
  shock: ['M4 8.5l7 7l5-4l12 12', 'M28 15.5v8h-8', 'M4 27.5h24'],
  lender: ['M16 11a5.5 5.5 0 1 1-11 0a5.5 5.5 0 1 1 11 0', 'M8.5 9.5h4M8.5 12.5h4', 'M15.5 16.5l10 10', 'M26 19v8h-8'],
}

function Icon({ name }: { name: string }) {
  return (
    <svg className="ico" viewBox="0 0 32 32" width="32" height="32" aria-hidden="true">
      {ICONS[name].map((d) => (
        <path key={d} d={d} pathLength={1} />
      ))}
    </svg>
  )
}

// n is what shows; say is what a screen reader reads instead, where a symbol would read badly.
const PROBLEM: { icon: string; n: string; say?: string; what: string; src: [string, string] }[] = [
  { icon: 'people', n: '~1.2 crore', say: 'About 1.2 crore', what: 'people did gig and platform work in FY25, up from 77 lakh in FY21', src: [PIB, 'Economic Survey 2025-26, via PIB'] },
  { icon: 'bank', n: '>70 %', say: 'Over 70 %', what: 'of 2,547 delivery drivers surveyed had never had a formal or digital loan', src: [IDI, 'IDinsight, 2024-25'] },
  { icon: 'shock', n: '₹61,456', what: 'average money shock, which 39 % of those drivers faced', src: [IDI, 'IDinsight, 2024-25'] },
  { icon: 'lender', n: '47 %', what: 'of the drivers hit by a shock borrowed from moneylenders', src: [IDI, 'IDinsight, 2024-25'] },
]

export function ProblemStrip() {
  return (
    <ul className="stats draw" aria-label="The problem in numbers">
      {PROBLEM.map((s, i) => (
        <li key={s.n} style={v({ '--i': i })}>
          <Icon name={s.icon} />
          <span className="stat-n">
            {s.say ? (
              <>
                <span className="sr">{s.say}</span>
                <span aria-hidden="true">{s.n}</span>
              </>
            ) : (
              s.n
            )}
          </span>
          <span>{s.what}</span>
          <a href={s.src[0]}>{s.src[1]}</a>
        </li>
      ))}
    </ul>
  )
}
