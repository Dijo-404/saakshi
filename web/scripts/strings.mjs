// Copies the app's own strings (rider/src/main/res/values{,-ta,-hi}) that the mock app uses into src/mock/strings.json.
// Run from web/: node scripts/strings.mjs. The JSON is committed so the site builds without the Android tree.
import { readdirSync, readFileSync, writeFileSync } from 'node:fs'

const RES = new URL('../../rider/src/main/res/', import.meta.url)
const MOCK = new URL('../src/mock/', import.meta.url)
const LANGS = { en: 'values', ta: 'values-ta', hi: 'values-hi' }

const unescape = (s) => {
  s = s.trim()
  if (s.startsWith('"') && s.endsWith('"')) s = s.slice(1, -1)
  return s
    .replace(/\\n/g, '\n')
    .replace(/\\(['"@?])/g, '$1')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&')
}

function read(dir) {
  const out = {}
  const path = new URL(dir + '/', RES)
  for (const f of readdirSync(path).filter((f) => f.endsWith('.xml'))) {
    const xml = readFileSync(new URL(f, path), 'utf8')
    for (const [, name, body] of xml.matchAll(/<string name="([a-z0-9_]+)"[^>]*>([\s\S]*?)<\/string>/g)) out[name] = unescape(body)
    for (const [, name, body] of xml.matchAll(/<plurals name="([a-z0-9_]+)"[^>]*>([\s\S]*?)<\/plurals>/g)) {
      out[name] = Object.fromEntries([...body.matchAll(/<item quantity="(\w+)">([\s\S]*?)<\/item>/g)].map(([, q, t]) => [q, unescape(t)]))
    }
  }
  return out
}

// Any quoted literal in the mock sources that names a string resource is a key it uses.
const src = readdirSync(MOCK).filter((f) => /\.tsx?$/.test(f)).map((f) => readFileSync(new URL(f, MOCK), 'utf8')).join('\n')
const used = new Set([...src.matchAll(/'([a-z][a-z0-9_]+)'/g)].map((m) => m[1]))

const all = Object.fromEntries(Object.entries(LANGS).map(([l, d]) => [l, read(d)]))
const json = Object.fromEntries(
  Object.entries(all).map(([l, s]) => [l, Object.fromEntries(Object.keys(all.en).filter((k) => used.has(k) && k in s).sort().map((k) => [k, s[k]]))]),
)
writeFileSync(new URL('strings.json', MOCK), JSON.stringify(json, null, 1) + '\n')
// The voice intent keywords (shared/voice/Intents.kt reads the same file), for the Ask tab.
writeFileSync(new URL('intents.json', MOCK), readFileSync(new URL('../../shared/src/main/resources/voice/intents.json', import.meta.url)))
console.log(Object.entries(json).map(([l, s]) => `${l}: ${Object.keys(s).length}`).join(', '))
