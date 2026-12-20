// The passport core lives in src/lib/passport (written separately). Loaded lazily so the
// landing page never waits on the crypto code, and the build still works if it is absent.
export type Status = 'VALID' | 'SIGNATURE_OK_KEY_NOT_VERIFIED' | 'INVALID' | 'EXPIRED'

export interface VerifyResult {
  status: Status
  reason?: string
  demo?: boolean
  subject?: string
  payload?: unknown
  summary?: unknown
}

export interface DemoPassport {
  qr: string
  file: string | Uint8Array | Blob
  payload?: unknown
}

interface Core {
  verifyInput(text: string, opts?: unknown): Promise<VerifyResult>
  createDemoPassport(opts?: unknown): Promise<DemoPassport>
}

const mods = import.meta.glob('./lib/passport/index.ts')

export async function core(): Promise<Core> {
  const load = mods['./lib/passport/index.ts']
  if (!load) throw new Error('The passport checker is not in this build yet.')
  return (await load()) as Core
}
