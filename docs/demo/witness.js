// Witness co-sign, the same rules as core/.../evidence/Witness.kt: a second phone signs the chain head
// with its own key, and the owner appends a WITNESS record that the next seal covers.

import { verifyAttestation } from "./attest.js";
import { derToRaw, rawToDer, sha256Hex } from "./evidence.js";

export const REQUEST_PREFIX = "thattu-witness1";
const METHOD_PREFIX = "witness co-sign v1";
const ECDSA = { name: "ECDSA", namedCurve: "P-256" };
const SIGN = { name: "ECDSA", hash: "SHA-256" };
const subtle = globalThis.crypto.subtle;

const b64url = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const unb64url = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));

/** The exact bytes a witness signs: the head, bound to the role they signed as. */
export async function message(head, role) {
  return new TextEncoder().encode(`${REQUEST_PREFIX}:${head}:${await sha256Hex(new TextEncoder().encode(role))}`);
}

export const fingerprint = (publicKey) => sha256Hex(publicKey);

/** What a witness phone produces; used by tests and the demo to make a co-signed sample. */
export async function signWitness(head, role, keyPair) {
  const raw = new Uint8Array(await subtle.sign(SIGN, keyPair.privateKey, await message(head, role)));
  const publicKey = new Uint8Array(await subtle.exportKey("spki", keyPair.publicKey));
  return { head, role, signature: rawToDer(raw), publicKey };
}

/** The WITNESS record fields a statement turns into (the caller adds id, time, device). */
export async function witnessFields(statement) {
  return {
    room: "Report",
    location: statement.role,
    kind: "WITNESS",
    measurement: null,
    method: `${METHOD_PREFIX}; key=${b64url(statement.publicKey)}; sig=${b64url(statement.signature)}`,
    calibration: null,
    measurementConfidence: 1,
    defectConfidence: 0,
    mediaSha256: [await fingerprint(statement.publicKey)],
    previousHash: statement.head,
  };
}

async function verify(publicKey, data, der) {
  try {
    const key = await subtle.importKey("spki", publicKey, ECDSA, false, ["verify"]);
    return await subtle.verify(SIGN, key, derToRaw(der), data);
  } catch {
    return false;
  }
}

const sameBytes = (a, b) => a.length === b.length && a.every((x, i) => x === b[i]);

/** Every WITNESS record, re-verified against the head it follows. Same fields as Kotlin's WitnessCheck. */
export async function checkWitnesses(records, sealKey, attestations = {}, now = Date.now()) {
  const out = [];
  for (const [index, r] of records.entries()) {
    if (r.kind !== "WITNESS") continue;
    const parts = Object.fromEntries(String(r.method).split("; ").map((p) => [p.split("=")[0], p.includes("=") ? p.slice(p.indexOf("=") + 1) : ""]));
    let key = null;
    let sig = null;
    try {
      key = parts.key ? unb64url(parts.key) : null;
      sig = parts.sig ? unb64url(parts.sig) : null;
    } catch {
      key = sig = null;
    }
    const fp = key ? await fingerprint(key) : null;
    const valid = Boolean(key && sig && String(r.method).startsWith(METHOD_PREFIX) &&
      r.mediaSha256?.length === 1 && r.mediaSha256[0] === fp &&
      (await verify(key, await message(r.previousHash, r.location), sig)));
    const certs = fp ? attestations[fp] : null;
    out.push({
      index,
      role: r.location,
      keyFingerprint: fp,
      valid,
      sameAsSealKey: Boolean(key && sealKey && sameBytes(key, sealKey)),
      attestation: certs?.length ? await verifyAttestation(certs, key, now) : null,
    });
  }
  return out;
}

/** The seal key plus each valid witness key of its own. */
export function independentKeys(checks) {
  return 1 + new Set(checks.filter((c) => c.valid && !c.sameAsSealKey).map((c) => c.keyFingerprint)).size;
}
