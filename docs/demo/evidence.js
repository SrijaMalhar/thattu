// Evidence records, hash chain and QR seal, matching core/.../evidence in the Kotlin app.
// Uses WebCrypto: SHA-256 for the chain, ECDSA P-256 for the seal.

export const GENESIS = "0".repeat(64);
const subtle = globalThis.crypto.subtle;

/** Up to six decimals, no trailing zeros, independent of locale. */
export function num(x) {
  if (!Number.isFinite(x)) throw new Error("evidence numbers must be finite");
  let s = x.toFixed(6);
  if (s.includes(".")) s = s.replace(/0+$/, "").replace(/\.$/, "");
  return s === "-0" ? "0" : s;
}

/** JSON string escaping exactly as CanonicalJson.kt does it. */
export function str(s) {
  let out = '"';
  for (const c of String(s)) {
    const code = c.codePointAt(0);
    if (c === '"') out += '\\"';
    else if (c === "\\") out += "\\\\";
    else if (c === "\n") out += "\\n";
    else if (c === "\r") out += "\\r";
    else if (c === "\t") out += "\\t";
    else if (code < 0x20) out += "\\u" + code.toString(16).padStart(4, "0");
    else out += c;
  }
  return out + '"';
}

/** Deterministic JSON with sorted keys, the exact bytes that get hashed. */
export function canonical(record) {
  const m = record.measurement;
  const fields = {
    app_version: str(record.appVersion),
    calibration: record.calibration == null ? "null" : str(record.calibration),
    captured_at: str(record.capturedAt),
    defect_confidence: num(record.defectConfidence),
    device: str(record.device),
    id: str(record.id),
    kind: str(record.kind),
    location: str(record.location),
    measurement: m ? `{"unit":${str(m.unit)},"value":${num(m.value)}}` : "null",
    measurement_confidence: num(record.measurementConfidence),
    media_sha256: `[${(record.mediaSha256 || []).map(str).join(",")}]`,
    method: str(record.method),
    previous_hash: str(record.previousHash),
    room: str(record.room),
  };
  return "{" + Object.keys(fields).sort().map((k) => `${str(k)}:${fields[k]}`).join(",") + "}";
}

export async function sha256Hex(bytes) {
  const digest = await subtle.digest("SHA-256", bytes);
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export const hashRecord = (record) => sha256Hex(new TextEncoder().encode(canonical(record)));

/** Append-only chain: each record carries the hash of the one before it. */
export class EvidenceChain {
  constructor(records = []) {
    this.records = [...records];
  }

  async head() {
    return this.records.length ? hashRecord(this.records[this.records.length - 1]) : GENESIS;
  }

  async append(fields) {
    const record = { ...fields, previousHash: await this.head() };
    this.records.push(record);
    return record;
  }

  /** Index of the first broken link, or -1 when the chain holds. */
  async firstBrokenLink() {
    let expected = GENESIS;
    for (let i = 0; i < this.records.length; i++) {
      if (this.records[i].previousHash !== expected) return i;
      expected = await hashRecord(this.records[i]);
    }
    return -1;
  }
}

// ---- Report seal: the chain head signed with ECDSA P-256, carried in a QR code ----

const PREFIX = "thattu1";
const ECDSA = { name: "ECDSA", namedCurve: "P-256" };
const SIGN = { name: "ECDSA", hash: "SHA-256" };

const b64url = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const unb64url = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));

function derInt(bytes) {
  let i = 0;
  while (i < bytes.length - 1 && bytes[i] === 0) i++;
  let v = bytes.slice(i);
  if (v[0] & 0x80) v = Uint8Array.of(0, ...v);
  return Uint8Array.of(0x02, v.length, ...v);
}

/** WebCrypto signs as raw r||s; the Kotlin app and Java verifiers expect DER. */
export function rawToDer(raw) {
  const r = derInt(raw.slice(0, 32));
  const s = derInt(raw.slice(32));
  return Uint8Array.of(0x30, r.length + s.length, ...r, ...s);
}

export function derToRaw(der) {
  const out = new Uint8Array(64);
  let p = 2;
  for (let k = 0; k < 2; k++) {
    const len = der[p + 1];
    let v = der.slice(p + 2, p + 2 + len);
    while (v.length > 32 && v[0] === 0) v = v.slice(1);
    out.set(v, 32 * (k + 1) - v.length);
    p += 2 + len;
  }
  return out;
}

export async function newSigningKey() {
  return subtle.generateKey(ECDSA, true, ["sign", "verify"]);
}

export async function seal(chain, keyPair) {
  const head = await chain.head();
  const raw = new Uint8Array(await subtle.sign(SIGN, keyPair.privateKey, new TextEncoder().encode(head)));
  const spki = new Uint8Array(await subtle.exportKey("spki", keyPair.publicKey));
  return { head, signature: rawToDer(raw), publicKey: spki };
}

export const toQrPayload = (s) => [PREFIX, s.head, b64url(s.signature), b64url(s.publicKey)].join(":");

export function fromQrPayload(payload) {
  const parts = String(payload).split(":");
  if (parts.length !== 4 || parts[0] !== PREFIX || parts[1].length !== 64) return null;
  try {
    return { head: parts[1], signature: unb64url(parts[2]), publicKey: unb64url(parts[3]) };
  } catch {
    return null;
  }
}

export async function isValid(s) {
  try {
    const key = await subtle.importKey("spki", s.publicKey, ECDSA, false, ["verify"]);
    return await subtle.verify(SIGN, key, derToRaw(s.signature), new TextEncoder().encode(s.head));
  } catch {
    return false;
  }
}

/** The seal is valid and the chain is intact and still ends at the sealed head. */
export async function sealMatches(s, chain) {
  return (await isValid(s)) && (await chain.firstBrokenLink()) === -1 && (await chain.head()) === s.head;
}
