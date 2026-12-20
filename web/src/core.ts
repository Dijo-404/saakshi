// Loaded on first use so the landing page never waits on the crypto code.
export type { Verdict, Summary, Status } from './lib/passport/index.ts'

export const core = () => import('./lib/passport/index.ts')
