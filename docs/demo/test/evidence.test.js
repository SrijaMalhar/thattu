import { test } from "node:test";
import assert from "node:assert/strict";
import { EvidenceChain, GENESIS, canonical, hashRecord, num, seal, sealMatches, sha256Hex } from "../evidence.js";

const base = {
  id: "r1", capturedAt: "2026-12-16T10:15:30Z", room: "Bathroom", location: "Tile C3", kind: "TAP",
  measurement: { value: 0.92, unit: "p_hollow" }, method: "tap test, 5 taps", calibration: null,
  measurementConfidence: 0.95, defectConfidence: 0.92, mediaSha256: ["ab", "cd"], device: "iQOO 16",
  appVersion: "0.1.0", previousHash: GENESIS,
};

test("canonical json is byte-identical to the kotlin encoder", () => {
  // Same record and expected string as CanonicalJsonTest.kt.
  const expected = '{"app_version":"0.1.0","calibration":null,"captured_at":"2026-12-16T10:15:30Z",' +
    '"defect_confidence":0.92,"device":"iQOO 16","id":"r1","kind":"TAP","location":"Tile C3",' +
    '"measurement":{"unit":"p_hollow","value":0.92},"measurement_confidence":0.95,' +
    `"media_sha256":["ab","cd"],"method":"tap test, 5 taps","previous_hash":"${GENESIS}","room":"Bathroom"}`;
  assert.equal(canonical(base), expected);
});

test("numbers format like the kotlin encoder", () => {
  assert.equal(num(0.1), "0.1");
  assert.equal(num(17.4550649), "17.455065");
  assert.equal(num(3), "3");
  assert.equal(num(-0), "0");
});

test("sha-256 of nothing", async () => {
  assert.equal(await sha256Hex(new Uint8Array()), "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
});

test("editing a record breaks the next link", async () => {
  const chain = new EvidenceChain();
  for (let i = 0; i < 4; i++) await chain.append({ ...base, id: `r${i}` });
  assert.equal(await chain.firstBrokenLink(), -1);
  chain.records[1] = { ...chain.records[1], defectConfidence: 0.1 };
  assert.equal(await chain.firstBrokenLink(), 2);
});

import { fromQrPayload, isValid, newSigningKey, toQrPayload } from "../evidence.js";

test("seal survives the qr round trip and catches tampering", async () => {
  const chain = new EvidenceChain();
  for (let i = 0; i < 3; i++) await chain.append({ ...base, id: `s${i}` });
  const s = await seal(chain, await newSigningKey());
  const back = fromQrPayload(toQrPayload(s));
  assert.ok(await sealMatches(back, chain));
  assert.ok(toQrPayload(s).length < 400);
  chain.records[2] = { ...chain.records[2], room: "Kitchen" };
  assert.equal(await sealMatches(back, chain), false);
  assert.equal(await isValid({ ...back, head: "f".repeat(64) }), false);
  assert.equal(fromQrPayload("hello"), null);
});


// ---- Adversarial: thousands of random forgeries, every one caught ----

/** Deterministic PRNG so a failure is reproducible from its seed. */
function rng(seed) {
  let a = seed >>> 0;
  return () => {
    a |= 0; a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const ROOMS = ["Kitchen", "Balcony", "Master bath", "Hall", "Bedroom 2"];
const METHODS = ["tap test, 5 taps", "gravity, 180-degree reversal", "camera, two-point reference"];
const KINDS = ["TAP", "SLOPE", "DRAIN", "PONDING", "CRACK", "DAMP", "PHOTO", "NOTE"];
const int = (r, n) => Math.floor(r() * n);

function randomFields(r, i) {
  return {
    id: `r${i}-${int(r, 100000)}`,
    capturedAt: new Date(1765000000000 + int(r, 2000000000)).toISOString(),
    room: ROOMS[int(r, ROOMS.length)],
    location: `Spot ${int(r, 50)}`,
    kind: KINDS[int(r, KINDS.length)],
    measurement: r() < 0.5 ? { value: r() * 50, unit: ["mm/m", "mm", "p"][int(r, 3)] } : null,
    method: METHODS[int(r, METHODS.length)],
    calibration: r() < 0.5 ? `ref ${int(r, 30)} mm` : null,
    measurementConfidence: r(),
    defectConfidence: r(),
    mediaSha256: Array.from({ length: int(r, 3) }, () => int(r, 1e9).toString(16)),
    device: "iQOO 16",
    appVersion: "0.1.0",
  };
}

function mutate(r, rec) {
  const c = { ...rec };
  switch (int(r, 11)) {
    case 0: c.id += "x"; break;
    case 1: c.room += " (service)"; break;
    case 2: c.location += "!"; break;
    case 3: c.kind = KINDS[(KINDS.indexOf(rec.kind) + 1) % KINDS.length]; break;
    case 4: c.measurement = { value: (rec.measurement?.value || 0) + 1, unit: rec.measurement?.unit || "mm" }; break;
    case 5: c.method += " (edited)"; break;
    case 6: c.calibration = (rec.calibration || "") + " tweaked"; break;
    case 7: c.measurementConfidence = rec.measurementConfidence > 0.5 ? rec.measurementConfidence - 0.4 : rec.measurementConfidence + 0.4; break;
    case 8: c.defectConfidence = rec.defectConfidence > 0.5 ? rec.defectConfidence - 0.4 : rec.defectConfidence + 0.4; break;
    case 9: c.mediaSha256 = [...rec.mediaSha256, "deadbeef"]; break;
    default: c.device = "Pixel 9"; break;
  }
  return c;
}

test("every random forgery on a sealed chain is caught (parity with EvidenceForgeryTest.kt)", async () => {
  const key = await newSigningKey();
  const ATTEMPTS = 400; // WebCrypto is async, so fewer than the core's 3000; same attack set.
  for (let seed = 0; seed < ATTEMPTS; seed++) {
    const r = rng(seed + 1);
    const size = 2 + int(r, 6);
    const chain = new EvidenceChain();
    for (let i = 0; i < size; i++) await chain.append(randomFields(r, i));
    const s = await seal(chain, key);
    assert.ok(await sealMatches(s, chain), `genuine chain should verify (seed ${seed})`);

    const records = [...chain.records];
    switch (int(r, 4)) {
      case 0: { const i = int(r, records.length); records[i] = mutate(r, records[i]); break; }
      case 1: { records.splice(int(r, records.length), 1); break; }
      case 2: {
        if (records.length >= 2) {
          const i = int(r, records.length); let j = int(r, records.length);
          if (j === i) j = (j + 1) % records.length;
          [records[i], records[j]] = [records[j], records[i]];
        } else records.push(mutate(r, records[0]));
        break;
      }
      default: { const i = int(r, records.length); records.splice(i, 0, records[i]); break; }
    }
    assert.ok(!(await sealMatches(s, new EvidenceChain(records))), `forgery slipped past the seal (seed ${seed})`);
  }
});

test("changing any field changes the record hash", async () => {
  for (let seed = 0; seed < 200; seed++) {
    const r = rng(seed + 1);
    const rec = { ...randomFields(r, 0), previousHash: GENESIS };
    const mutated = { ...mutate(r, rec), previousHash: GENESIS };
    if (canonical(mutated) === canonical(rec)) continue;
    assert.notEqual(await hashRecord(rec), await hashRecord(mutated), `a changed field left the hash untouched (seed ${seed})`);
  }
});
