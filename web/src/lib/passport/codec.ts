// QR and .saakshi encodings (docs/passport.md §3–4), mirroring shared/passport/Codec.kt and Crypto.kt.
import { encode, parse, type Json } from './canonical.ts';

export const PREFIX = 'SAAKSHI1.';
const MAX_INFLATED = 64 * 1024;

export type Envelope = { p: { [key: string]: Json }; s: string; k: string; chain: string[] };

export function b64enc(bytes: Uint8Array): string {
  let bin = '';
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

// Like java.util.Base64.getUrlDecoder(): url alphabet only, padding optional but correct when present.
export function b64dec(text: string): Uint8Array {
  if (!/^[A-Za-z0-9_-]*={0,2}$/.test(text)) throw new Error('bad base64url');
  const body = text.replace(/=+$/, '');
  if (body.length % 4 === 1 || (body.length !== text.length && text.length % 4 !== 0)) throw new Error('bad base64url length');
  const bin = atob(body.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - (body.length % 4)) % 4));
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}

async function pipe(bytes: Uint8Array, stream: CompressionStream | DecompressionStream, limit = Infinity): Promise<Uint8Array> {
  const reader = new Blob([bytes as BlobPart]).stream().pipeThrough(stream).getReader();
  const parts: Uint8Array[] = [];
  let size = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    size += value.length;
    if (size > limit) {
      await reader.cancel();
      throw new Error('inflated passport too large');
    }
    parts.push(value);
  }
  const out = new Uint8Array(size);
  let at = 0;
  for (const p of parts) out.set(p, (at += p.length) - p.length);
  return out;
}

// 'deflate' is the zlib format, the same as java.util.zip.Deflater's default.
export const deflate = (bytes: Uint8Array) => pipe(bytes, new CompressionStream('deflate'));
export const inflate = (bytes: Uint8Array) => pipe(bytes, new DecompressionStream('deflate'), MAX_INFLATED);

const isObject = (v: Json | undefined): v is { [key: string]: Json } => typeof v === 'object' && v !== null && !Array.isArray(v);

function text(v: Json | undefined): string {
  if (typeof v !== 'string') throw new Error('expected a string');
  return v;
}

export async function read(input: string): Promise<Envelope> {
  const trimmed = input.trim();
  const body = trimmed.startsWith(PREFIX)
    ? new TextDecoder('utf-8', { fatal: false }).decode(await inflate(b64dec(trimmed.slice(PREFIX.length))))
    : trimmed;
  const root = parse(body);
  if (!isObject(root)) throw new Error('envelope is not an object');
  if (!Object.keys(root).every((k) => ['p', 's', 'k', 'chain'].includes(k))) throw new Error('unknown envelope field');
  if (!isObject(root.p)) throw new Error('missing p');
  // As in Codec.kt, a chain that is not an array counts as no chain.
  const chain = Array.isArray(root.chain) ? root.chain.map(text) : [];
  return { p: root.p, s: text(root.s), k: text(root.k), chain };
}

export async function qr(e: Envelope): Promise<string> {
  return PREFIX + b64enc(await deflate(new TextEncoder().encode(encode({ p: e.p, s: e.s, k: e.k }))));
}

export const file = (e: Envelope): string => encode({ p: e.p, s: e.s, k: e.k, chain: e.chain });

export async function sha256(bytes: Uint8Array): Promise<Uint8Array> {
  return new Uint8Array(await crypto.subtle.digest('SHA-256', bytes as BufferSource));
}

export const subjectOf = async (spki: Uint8Array): Promise<string> => b64enc(await sha256(spki)).slice(0, 16);

// DER ECDSA-Sig-Value { r INTEGER, s INTEGER } -> raw r||s (32 bytes each) for WebCrypto; strict, no trailing data.
export function derToRaw(der: Uint8Array): Uint8Array {
  let pos = 0;
  const byte = () => {
    if (pos >= der.length) throw new Error('truncated signature');
    return der[pos++];
  };
  if (byte() !== 0x30) throw new Error('not a sequence');
  let len = byte();
  if (len === 0x81) len = byte();
  else if (len > 0x7f) throw new Error('bad length');
  if (len !== der.length - pos) throw new Error('bad sequence length');
  const out = new Uint8Array(64);
  for (const at of [0, 32]) {
    if (byte() !== 0x02) throw new Error('not an integer');
    const n = byte();
    if (n < 1 || n > 33 || pos + n > der.length) throw new Error('bad integer length');
    let v = der.subarray(pos, pos + n);
    pos += n;
    if (v[0] & 0x80) throw new Error('negative integer');
    if (n > 1 && v[0] === 0 && !(v[1] & 0x80)) throw new Error('non-minimal integer');
    if (v[0] === 0) v = v.subarray(1);
    if (v.length > 32) throw new Error('integer too large');
    out.set(v, at + 32 - v.length);
  }
  if (pos !== der.length) throw new Error('trailing signature data');
  return out;
}

export function rawToDer(raw: Uint8Array): Uint8Array {
  const int = (v: Uint8Array) => {
    let i = 0;
    while (i < v.length - 1 && v[i] === 0) i++;
    const body = v[i] & 0x80 ? [0, ...v.subarray(i)] : [...v.subarray(i)];
    return [0x02, body.length, ...body];
  };
  const seq = [...int(raw.subarray(0, 32)), ...int(raw.subarray(32))];
  return Uint8Array.from([0x30, seq.length, ...seq]);
}

export async function verifySig(spki: Uint8Array, data: Uint8Array, der: Uint8Array): Promise<boolean> {
  try {
    const key = await crypto.subtle.importKey('spki', spki as BufferSource, { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
    return await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, key, derToRaw(der) as BufferSource, data as BufferSource);
  } catch {
    return false;
  }
}
