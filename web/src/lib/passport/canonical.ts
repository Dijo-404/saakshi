// Canonical JSON (docs/passport.md §2), mirroring shared/passport/Canonical.kt.
export type Json = string | number | boolean | Json[] | { [key: string]: Json };

const MAX = 2 ** 53;
const BIG_MAX = 2n ** 53n;
const INTEGER = /^-?(0|[1-9][0-9]*)$/;

function integer(text: string): number {
  if (text.length > 17 || !INTEGER.test(text)) throw new Error(`not an integer: ${text}`);
  const n = BigInt(text);
  if (n < -BIG_MAX || n > BIG_MAX) throw new Error(`integer out of range: ${text}`);
  return Number(n);
}

function byCodePoint(a: string, b: string): number {
  const x = Array.from(a, (c) => c.codePointAt(0)!);
  const y = Array.from(b, (c) => c.codePointAt(0)!);
  for (let i = 0; i < Math.min(x.length, y.length); i++) if (x[i] !== y[i]) return x[i] - y[i];
  return x.length - y.length;
}

const ESCAPES: Record<string, string> = { '"': '\\"', '\\': '\\\\', '\b': '\\b', '\f': '\\f', '\n': '\\n', '\r': '\\r', '\t': '\\t' };

function string(text: string): string {
  let out = '"';
  for (const c of text) {
    const code = c.charCodeAt(0);
    out += ESCAPES[c] ?? (code < 0x20 ? '\\u' + code.toString(16).padStart(4, '0') : c);
  }
  return out + '"';
}

export function encode(value: Json): string {
  if (value === null || value === undefined) throw new Error('null is not canonical');
  if (typeof value === 'string') return string(value);
  if (typeof value === 'boolean') return String(value);
  if (typeof value === 'number') {
    if (!Number.isSafeInteger(value) && Math.abs(value) !== MAX) throw new Error(`not an integer: ${value}`);
    return integer(String(value)).toString();
  }
  if (Array.isArray(value)) return '[' + value.map(encode).join(',') + ']';
  return '{' + Object.keys(value).sort(byCodePoint).map((k) => string(k) + ':' + encode(value[k])).join(',') + '}';
}

export function parse(text: string): Json {
  let pos = 0;
  const fail = (what: string): never => {
    throw new Error(`${what} at ${pos}`);
  };
  const space = () => {
    while (pos < text.length && ' \t\r\n'.includes(text[pos])) pos++;
  };
  const expect = (c: string) => {
    if (text[pos] !== c) fail(`expected '${c}'`);
    pos++;
  };
  const str = (): string => {
    pos++;
    let out = '';
    for (;;) {
      if (pos >= text.length) fail('unterminated string');
      const c = text[pos++];
      if (c === '"') return out;
      if (c < ' ') fail('control character in string');
      if (c !== '\\') {
        out += c;
        continue;
      }
      if (pos >= text.length) fail('unterminated escape');
      const e = text[pos++];
      if (e === '"' || e === '\\' || e === '/') out += e;
      else if (e === 'b') out += '\b';
      else if (e === 'f') out += '\f';
      else if (e === 'n') out += '\n';
      else if (e === 'r') out += '\r';
      else if (e === 't') out += '\t';
      else if (e === 'u') {
        const hex = text.slice(pos, pos + 4);
        if (!/^[0-9a-fA-F]{4}$/.test(hex)) fail('bad \\u escape');
        out += String.fromCharCode(parseInt(hex, 16));
        pos += 4;
      } else fail(`bad escape \\${e}`);
    }
  };
  const value = (): Json => {
    space();
    if (pos >= text.length) fail('unexpected end');
    const c = text[pos];
    if (c === '{') {
      pos++;
      const obj: { [key: string]: Json } = {};
      space();
      if (text[pos] === '}') return pos++, obj;
      for (;;) {
        space();
        if (text[pos] !== '"') fail('expected key');
        const key = str();
        space();
        expect(':');
        if (Object.hasOwn(obj, key)) fail(`duplicate key ${key}`);
        // defineProperty keeps a "__proto__" key plain data instead of a prototype change.
        Object.defineProperty(obj, key, { value: value(), enumerable: true, writable: true, configurable: true });
        space();
        if (text[pos] === '}') return pos++, obj;
        expect(',');
      }
    }
    if (c === '[') {
      pos++;
      const items: Json[] = [];
      space();
      if (text[pos] === ']') return pos++, items;
      for (;;) {
        items.push(value());
        space();
        if (text[pos] === ']') return pos++, items;
        expect(',');
      }
    }
    if (c === '"') return str();
    if (text.startsWith('true', pos)) return (pos += 4), true;
    if (text.startsWith('false', pos)) return (pos += 5), false;
    if (c === '-' || (c >= '0' && c <= '9')) {
      const start = pos;
      if (text[pos] === '-') pos++;
      while (pos < text.length && text[pos] >= '0' && text[pos] <= '9') pos++;
      return integer(text.slice(start, pos));
    }
    return fail(`unexpected '${c}'`);
  };
  const doc = value();
  space();
  if (pos !== text.length) fail('trailing data');
  return doc;
}
