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
