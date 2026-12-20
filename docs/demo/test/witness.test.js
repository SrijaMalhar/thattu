import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { checkBundle, decodeBundle } from "../bundle.js";
import { EvidenceChain, hashRecord, newSigningKey, seal } from "../evidence.js";
import { checkWitnesses, independentKeys, signWitness, witnessFields } from "../witness.js";

const here = new URL(".", import.meta.url);
const fixture = readFileSync(new URL("fixtures/witnessed.thattu.json", here), "utf8");
const now = Date.parse("2026-12-21T00:00:00Z");

test("parity: the report co-signed in Kotlin shows 2 independent keys here too", async () => {
  const c = await checkBundle(decodeBundle(fixture), now);
  assert.equal(c.intact, true);
  assert.equal(c.independentKeys, 2);
  assert.equal(c.witnesses[0].role, "Society secretary, Block B");
  assert.equal(c.witnesses[0].valid, true);
});

test("removing the witness record from the Kotlin sample breaks the seal", async () => {
  const root = JSON.parse(fixture);
  root.records = root.records.filter((r) => r.kind !== "WITNESS");
  const c = await checkBundle(decodeBundle(JSON.stringify(root)), now);
  assert.equal(c.intact, false);
  assert.equal(c.independentKeys, 1);
});

test("changing the witness role is caught, and the owner cannot witness themselves", async () => {
  const owner = await newSigningKey();
  const other = await newSigningKey();
  const base = {
    id: "r1", capturedAt: "2026-12-20T10:00:00Z", room: "Hall", location: "Tile A1", kind: "TAP",
    measurement: { value: 0.9, unit: "p_hollow" }, method: "tap test", calibration: null,
    measurementConfidence: 0.9, defectConfidence: 0.9, mediaSha256: [], device: "x", appVersion: "0.2.0",
  };
  const chain = new EvidenceChain([{ ...base, previousHash: "0".repeat(64) }]);
  const head = await chain.head();
  const ok = { id: "w1", capturedAt: "2026-12-20T10:05:00Z", device: "x", appVersion: "0.2.0", ...(await witnessFields(await signWitness(head, "Neighbour", other))) };
  const self = { ...ok, ...(await witnessFields(await signWitness(head, "Me", owner))) };
  const ownerKey = (await seal(chain, owner)).publicKey;
  const checks = await checkWitnesses([chain.records[0], ok, { ...ok, location: "Builder engineer" }, self], ownerKey);
  assert.deepEqual(checks.map((x) => x.valid), [true, false, true]);
  assert.equal(checks[2].sameAsSealKey, true);
  assert.equal(independentKeys(checks), 2);
  assert.ok((await hashRecord(ok)).length === 64);
});
