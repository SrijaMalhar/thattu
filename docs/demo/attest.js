// Android key attestation, checked in the browser: the same rules as core/.../evidence/KeyAttestation.kt.
// Parses just enough X.509 and DER to verify each signature with WebCrypto and read the key description.

const subtle = globalThis.crypto.subtle;

/** Google's hardware attestation roots (SubjectPublicKeyInfo, base64), from android.googleapis.com/attestation/root. */
export const GOOGLE_ROOT_KEYS = [
  "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAr7bHgiuxpwHsK7Qui8xUFmOr75gvMsd/dTEDDJdSSxtf6An7xyqpRR90PL2abxM1dEqlXnf2tqw1Ne4Xwl5jlRfdnJLmN0pTy/4lj4/7tv0Sk3iiKkypnEUtR6WfMgH0QZfKHM1+di+y9TFRtv6y//0rb+T+W8a9nsNL/ggjnar86461qO0rOs2cXjp3kOG1FEJ5MVmFmBGtnrKpa73XpXyTqRxB/M0n1n/W9nGqC4FSYa04T6N5RIZGBN2z2MT5IKGbFlbC8UrW0DxW7AYImQQcHtGl/m00QLVWutHQoVJYnFPlXTcHYvASLu+RhhsbDmxMgJJ0mcDpvsC4PjvB+TxywElgS70vE0XmLD+OJtvsBslHZvPBKCOdT0MS+tgSOIfga+z1Z1g7+DVagf7quvmag8jfPioyKvxnK/EgsTUVi2ghzq8wm27ud/mIM7AY2qEORR8Go3TVB4HzWQgpZrt3i5MIlCaY504LzSRiigHCzAPlHws+W0rB5N+er5/2pJKnfBSDiCiFAVtCLOZ7gLiMm0jhO2B6tUXHI/+MRPjy02i59lINMRRev56GKtcd9qO/0kUJWdZTdA2XoS82ixPvZtXQpUpuL12ab+9EaDK8Z4RHJYYfCT3Q5vNAXaiWQ+8PTWm2QgBR/bkwSWc+NpUFgNPN9PvQi8WEg5UmAGMCAwEAAQ==",
  "MHYwEAYHKoZIzj0CAQYFK4EEACIDYgAEI9ojcU7fPlsFCjxy6IRqzgeOoK0b+YsV9FPQywiyw8EQRTkJ9u3qwfnI4DGoSLlBqClTXJfgfCcZvs60FikNMHnu4fkRzObfgDkU2KNXezT9/RQ+XvNslxPHrHCowhGr",
];

const KEY_DESCRIPTION_OID = "1.3.6.1.4.1.11129.2.1.17";
const ROOT_OF_TRUST_TAG = 704;

// ---------- DER ----------

export function derRead(bytes, start = 0) {
  let p = start;
  const first = bytes[p++];
  let tag = first & 0x1f;
  if (tag === 0x1f) {
    tag = 0;
    let b;
    do { b = bytes[p++]; tag = (tag << 7) | (b & 0x7f); } while (b & 0x80);
  }
  let len = bytes[p++];
  if (len & 0x80) {
    const n = len & 0x7f;
    if (n < 1 || n > 4) throw new Error("unsupported length");
    len = 0;
    for (let i = 0; i < n; i++) len = len * 256 + bytes[p++];
  }
  if (p + len > bytes.length) throw new Error("truncated");
  return { tag, constructed: (first & 0x20) !== 0, cls: first >> 6, start, headerEnd: p, end: p + len, content: bytes.subarray(p, p + len) };
}

export function derChildren(content) {
  const out = [];
  for (let p = 0; p < content.length;) { const e = derRead(content, p); out.push(e); p = e.end; }
  return out;
}

export const derInt = (c) => c.reduce((acc, b, i) => (i === 0 && b & 0x80 ? b - 256 : acc * 256 + b), 0);

function oid(c) {
  const parts = [Math.floor(c[0] / 40), c[0] % 40];
  let v = 0;
  for (let i = 1; i < c.length; i++) { v = v * 128 + (c[i] & 0x7f); if (!(c[i] & 0x80)) { parts.push(v); v = 0; } }
  return parts.join(".");
}

function time(e) {
  const s = new TextDecoder().decode(e.content);
  const full = e.tag === 23 ? (Number(s.slice(0, 2)) >= 50 ? "19" : "20") + s : s; // UTCTime or GeneralizedTime
  return Date.UTC(+full.slice(0, 4), +full.slice(4, 6) - 1, +full.slice(6, 8), +full.slice(8, 10), +full.slice(10, 12), +full.slice(12, 14));
}

const b64 = (bytes) => btoa(String.fromCharCode(...bytes));
export const fromB64 = (s) => Uint8Array.from(atob(s.replace(/\s+/g, "")), (c) => c.charCodeAt(0));
export const pemToDer = (pem) => fromB64(pem.replace(/-----(BEGIN|END) CERTIFICATE-----/g, ""));

// ---------- X.509 ----------

/** The parts of a certificate the checks need. */
export function parseCert(der) {
  const cert = derRead(der);
  const [tbs, sigAlg, sigBits] = derChildren(cert.content);
  const t = derChildren(tbs.content);
  const i = t[0].cls === 2 ? 1 : 0; // skip the [0] version
  const validity = derChildren(t[i + 3].content);
  const spki = t[i + 5];
  const extensions = {};
  const ext = t.find((e) => e.cls === 2 && e.tag === 3);
  if (ext) {
    for (const x of derChildren(derRead(ext.content).content)) {
      const f = derChildren(x.content);
      extensions[oid(f[0].content)] = f[f.length - 1].content;
    }
  }
  return {
    tbs: cert.content.subarray(tbs.start, tbs.end),
    signatureAlgorithm: oid(derChildren(sigAlg.content)[0].content),
    signature: sigBits.content.subarray(1), // drop the unused-bits byte
    spki: tbs.content.subarray(spki.start, spki.end),
    spkiAlgorithm: oid(derChildren(derChildren(spki.content)[0].content)[0].content),
    curve: (() => { const a = derChildren(derChildren(spki.content)[0].content); return a[1] && a[1].tag === 6 ? oid(a[1].content) : null; })(),
    notBefore: time(validity[0]),
    notAfter: time(validity[1]),
    extensions,
  };
}

const CURVES = { "1.2.840.10045.3.1.7": ["P-256", 32], "1.3.132.0.34": ["P-384", 48] };
const HASHES = { "1.2.840.113549.1.1.11": "SHA-256", "1.2.840.113549.1.1.12": "SHA-384", "1.2.840.10045.4.3.2": "SHA-256", "1.2.840.10045.4.3.3": "SHA-384" };

function ecdsaRaw(der, size) {
  const [r, s] = derChildren(derRead(der).content).map((e) => {
    let v = e.content;
    while (v.length > size && v[0] === 0) v = v.subarray(1);
    const out = new Uint8Array(size);
    out.set(v, size - v.length);
    return out;
  });
  return Uint8Array.of(...r, ...s);
}

/** True when `cert` is signed by the key in `issuer`. */
export async function signedBy(cert, issuer) {
  const hash = HASHES[cert.signatureAlgorithm];
  if (!hash) return false;
  try {
    if (issuer.spkiAlgorithm === "1.2.840.113549.1.1.1") {
      const key = await subtle.importKey("spki", issuer.spki, { name: "RSASSA-PKCS1-v1_5", hash }, false, ["verify"]);
      return await subtle.verify("RSASSA-PKCS1-v1_5", key, cert.signature, cert.tbs);
    }
    const curve = CURVES[issuer.curve];
    if (issuer.spkiAlgorithm !== "1.2.840.10045.2.1" || !curve) return false;
    const key = await subtle.importKey("spki", issuer.spki, { name: "ECDSA", namedCurve: curve[0] }, false, ["verify"]);
    return await subtle.verify({ name: "ECDSA", hash }, key, ecdsaRaw(cert.signature, curve[1]), cert.tbs);
  } catch {
    return false;
  }
}

function keyDescription(ext) {
  try {
    const fields = derChildren(derRead(ext).content);
    const keyLevel = ["SOFTWARE", "TEE", "STRONGBOX"][derInt(fields[3].content)] ?? "UNKNOWN";
    let verifiedBoot = "UNKNOWN", bootloaderLocked = null;
    const rot = derChildren(fields[7].content).find((e) => e.tag === ROOT_OF_TRUST_TAG);
    if (rot) {
      const r = derChildren(derRead(rot.content).content);
      bootloaderLocked = r[1].content[0] !== 0;
      verifiedBoot = ["VERIFIED", "SELF_SIGNED", "UNVERIFIED", "FAILED"][derInt(r[2].content)] ?? "UNKNOWN";
    }
    return { keyLevel, challenge: fields[4].content, verifiedBoot, bootloaderLocked };
  } catch {
    return null;
  }
}

/** Same result shape and problem wording as KeyAttestation.verify in the app. */
export async function verifyAttestation(chainDer, sealSpki, at = Date.now(), roots = GOOGLE_ROOT_KEYS) {
  let certs;
  try { certs = chainDer.map(parseCert); } catch {
    return { chainValid: false, rootTrusted: false, keyMatches: false, keyLevel: "UNKNOWN", verifiedBoot: "UNKNOWN", bootloaderLocked: null, challenge: new Uint8Array(), problems: ["certificates could not be read"], trustworthy: false };
  }
  const problems = [];
  if (certs.length < 2) problems.push("chain is too short to reach a root");
  let chainValid = certs.length >= 2;
  for (let i = 0; i < certs.length - 1; i++) {
    if (!(await signedBy(certs[i], certs[i + 1]))) { chainValid = false; problems.push(`certificate ${i + 1} is not signed by certificate ${i + 2}`); }
    if (at < certs[i].notBefore || at > certs[i].notAfter) { chainValid = false; problems.push(`certificate ${i + 1} is not valid on ${new Date(at).toISOString()}`); }
  }
  const rootTrusted = certs.length > 0 && roots.includes(b64(certs[certs.length - 1].spki));
  if (!rootTrusted) problems.push("chain does not end in a Google attestation root");
  const keyMatches = !!sealSpki && certs.length > 0 && b64(certs[0].spki) === b64(sealSpki);
  if (sealSpki && !keyMatches) problems.push("attested key is not the seal key");
  const d = certs.length ? keyDescription(certs[0].extensions[KEY_DESCRIPTION_OID] ?? new Uint8Array()) : null;
  if (!d) problems.push("leaf certificate has no key description");
  const keyLevel = d?.keyLevel ?? "UNKNOWN";
  return {
    chainValid, rootTrusted, keyMatches, keyLevel,
    verifiedBoot: d?.verifiedBoot ?? "UNKNOWN",
    bootloaderLocked: d?.bootloaderLocked ?? null,
    challenge: d?.challenge ?? new Uint8Array(),
    problems,
    trustworthy: chainValid && rootTrusted && keyMatches && (keyLevel === "TEE" || keyLevel === "STRONGBOX"),
  };
}
