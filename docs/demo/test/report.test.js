import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { derInt, derRead, pemToDer, verifyAttestation, parseCert } from "../attest.js";
import { checkBundle, clockIssues, decodeBundle, latestAnchor } from "../bundle.js";

const here = new URL(".", import.meta.url);
const fixture = readFileSync(new URL("fixtures/report.thattu.json", here), "utf8");
const chain = (prefix) => [0, 1, 2, 3].map((i) =>
  pemToDer(readFileSync(new URL(`../../../core/src/test/resources/attestation/${prefix}_cert${i}.pem`, here), "utf8")));
const whileCurrent = Date.parse("2026-12-19T00:00:00Z");
const now = Date.parse("2026-12-20T12:00:00Z");

test("a report written by the kotlin app checks out in the browser", async () => {
  const b = decodeBundle(fixture);
  assert.ok(b);
  const c = await checkBundle(b, now);
  assert.equal(c.records, 4);
  assert.equal(c.intact, true);
  assert.equal(b.seal.head, "5722680345a7505817c68e872bf05b4bccf040c067110affe949a37b612a5e9d");
  assert.equal(b.records[1].location, "ಶೌಚಾಲಯ floor");
  assert.equal(c.attestation, null);
  assert.deepEqual(c.clockIssues, []);
});

test("an edited value in the report is caught at its link", async () => {
  const c = await checkBundle(decodeBundle(fixture.replace('"value":-3.25', '"value":12.5')), now);
  assert.equal(c.intact, false);
  assert.equal(c.firstBrokenLink, 2);
  assert.equal(c.sealValid, true);
});

test("a dropped last record no longer matches the seal", async () => {
  const root = JSON.parse(fixture);
  root.records.pop();
  const c = await checkBundle(decodeBundle(JSON.stringify(root)), now);
  assert.equal(c.firstBrokenLink, null);
  assert.equal(c.headMatches, false);
  assert.equal(c.intact, false);
});

test("attestation matches the kotlin verifier on google's sample chains", async () => {
  const tee = chain("tee");
  const r = await verifyAttestation(tee, parseCert(tee[0]).spki, whileCurrent);
  assert.deepEqual(r.problems, []);
  assert.equal(r.keyLevel, "TEE");
  assert.equal(new TextDecoder().decode(r.challenge), "abc");
  assert.equal(r.trustworthy, true);

  const other = chain("testroot_strongbox");
  const o = await verifyAttestation(other, parseCert(other[0]).spki, whileCurrent);
  assert.equal(o.chainValid, true);
  assert.equal(o.keyLevel, "STRONGBOX");
  assert.deepEqual(o.problems, ["chain does not end in a Google attestation root"]);

  const spliced = [other[0], ...tee.slice(1)];
  const s = await verifyAttestation(spliced, parseCert(spliced[0]).spki, whileCurrent);
  assert.ok(s.problems.includes("certificate 1 is not signed by certificate 2"));
  assert.equal(s.trustworthy, false);

  const late = await verifyAttestation(tee, parseCert(tee[0]).spki, Date.parse("2029-01-01T00:00:00Z"));
  assert.equal(late.chainValid, false);
});

test("der reads high tag numbers and long lengths, and junk is not a bundle", () => {
  const bytes = Uint8Array.of(0xbf, 0x85, 0x40, 0x82, 0x01, 0x2c, ...new Uint8Array(300));
  const e = derRead(bytes);
  assert.equal(e.tag, 704);
  assert.equal(e.content.length, 300);
  assert.equal(derInt(Uint8Array.of(0xff)), -1);
  assert.equal(derInt(Uint8Array.of(1, 0)), 256);
  assert.equal(decodeBundle("hello"), null);
  assert.equal(decodeBundle('{"format":"other"}'), null);
});

test("clock rules match the kotlin ClockCheck, including time anchors", () => {
  const t0 = Date.parse("2026-12-15T10:00:00Z");
  const at = (ms) => new Date(ms).toISOString().replace(/\.000Z$/, "Z");
  const rec = (ms, extra = {}) => ({ capturedAt: at(ms), kind: "TAP", measurement: { value: 0.2, unit: "p_hollow" }, ...extra });
  const anchor = (ms, offsetS) => rec(ms, { kind: "NOTE", measurement: { value: offsetS, unit: "clock_offset_s" } });
  const day = 86400000;

  // Clock set 40 days back before the inspection: only the anchor can tell.
  const early = t0 - 40 * day;
  const wrong = [rec(early), rec(early + 60000), anchor(early + 120000, -40 * 86400)];
  assert.deepEqual(clockIssues(wrong, t0), [{ index: 2, kind: "WRONG_AT_ANCHOR", byMs: 40 * day }]);
  assert.deepEqual(latestAnchor(wrong), { index: 2, offsetS: -40 * 86400 });

  assert.deepEqual(clockIssues([rec(t0), anchor(t0 + 30000, 1.5)], t0 + 60000), []);
  assert.equal(clockIssues([rec(t0), rec(t0 + 600000), rec(t0 - 40 * day)], t0 + 3600000)[0].kind, "STEPS_BACK");
  assert.equal(clockIssues([rec(t0 + 30 * day)], t0)[0].kind, "IN_THE_FUTURE");
  assert.equal(latestAnchor([rec(t0)]), null);
});
