import { test } from "node:test";
import assert from "node:assert/strict";
import { EvidenceChain, GENESIS, canonical, num, sha256Hex } from "../evidence.js";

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

import { fromQrPayload, isValid, newSigningKey, seal, sealMatches, toQrPayload } from "../evidence.js";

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
