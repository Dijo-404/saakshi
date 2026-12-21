// Drives the first-visit boot screen in index.html. Each line turns "ok" when its real step is done:
// fonts, the page's first render, then the hero's 3D card if it is on the first screen. It leaves as soon
// as those are done, or at 1.2 s if the card is slower; it never waits past the page's own readiness.
type Step = 'fonts' | 'page' | 'card'
const WEIGHT: Record<Step, number> = { fonts: 3, page: 4, card: 3 }
const CAP_MS = 1200

const el = document.getElementById('boot')
const shown = !!el && !el.hidden
if (el && !shown) el.remove()

const done = new Set<Step>()
let finished = false
let release!: () => void
/** Resolves when the boot screen starts to leave (at once on a repeat visit): reveals and count-ups wait for it. */
export const booted = new Promise<void>((r) => (release = r))
/** Milliseconds from navigation start to the page's first render. */
export let readyAt = 0

export function mark(step: Step, note = 'ok') {
  if (done.has(step)) return
  done.add(step)
  if (step === 'page') readyAt = Math.round(performance.now())
  if (shown && el!.isConnected) {
    const i = el!.querySelector(`[data-s="${step}"] i`)
    if (i) (i.textContent = note), i.classList.add('ok')
    const n = [...done].reduce((a, s) => a + WEIGHT[s], 0)
    el!.querySelector('.fill')!.textContent = '#'.repeat(n) + '.'.repeat(10 - n)
  }
  check()
}

function check() {
  if (finished || !done.has('page') || (shown && !done.has('fonts'))) return
  const left = CAP_MS - performance.now()
  if (!shown || done.has('card') || left <= 0) return finish()
  // Where the card starts below the first screen (a phone), the page is ready without it: one layout read, once.
  const card = document.querySelector('.scene')
  if (card && card.getBoundingClientRect().top >= innerHeight) return mark('card', 'below the fold')
  setTimeout(check, left)
}

function finish() {
  finished = true
  release()
  if (!shown || !el!.isConnected) return
  el!.querySelector('.pct')!.textContent = 'ready'
  el!.classList.add('out')
  setTimeout(() => el!.remove(), 320)
}

if (document.fonts) document.fonts.ready.then(() => mark('fonts'))
else mark('fonts')
