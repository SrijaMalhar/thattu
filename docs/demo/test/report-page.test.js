import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { checkBundle, decodeBundle } from "../bundle.js";
import {
  extractSummary,
  formatMeasurement,
  isFinding,
  recordLabel,
  renderReportBody,
  verdictLine,
} from "../report-page.js";

const here = new URL(".", import.meta.url);
const fixture = readFileSync(new URL("fixtures/report.thattu.json", here), "utf8");
const now = Date.parse("2026-12-20T12:00:00Z");

test("extractSummary pulls the fields a printed page needs", () => {
  const s = extractSummary(decodeBundle(fixture));
  assert.equal(s.recordCount, 4);
  // Fixture has TAP, DRAIN, CRACK, NOTE — three findings, one supporting note.
  assert.equal(s.findingCount, 3);
  assert.equal(s.noteCount, 1);
  assert.equal(s.device, "iQOO 16");
  assert.equal(s.appVersion, "0.2.0");
  assert.deepEqual(s.rooms, ["Bathroom"]);
  assert.equal(s.sealHead.length, 64);
  assert.ok(s.shortSeal.includes("…"));
  assert.ok(s.first.startsWith("2026-12-15T10:00"));
  assert.ok(s.last.startsWith("2026-12-15T10:03"));
});

test("formatMeasurement speaks a reader's language, not units from the wire", () => {
  assert.equal(formatMeasurement({ measurement: { unit: "p_hollow", value: 0.923457 } }), "92.3% hollow probability");
  assert.equal(formatMeasurement({ measurement: { unit: "mm/m", value: -3.25 } }), "-3.25 mm/m fall");
  assert.equal(formatMeasurement({ measurement: { unit: "mm", value: 1.44 } }), "1.44 mm wide");
  assert.equal(formatMeasurement({ measurement: null }), "");
});

test("isFinding separates evidence findings from supporting notes", () => {
  assert.equal(isFinding({ kind: "TAP" }), true);
  assert.equal(isFinding({ kind: "DRAIN" }), true);
  assert.equal(isFinding({ kind: "CRACK" }), true);
  assert.equal(isFinding({ kind: "NOTE" }), false);
  assert.equal(recordLabel({ kind: "TAP" }), "Hollow tile");
  assert.equal(recordLabel({ kind: "DRAIN" }), "Floor slope");
});

test("verdictLine says plainly whether the printed copy still matches the seal", async () => {
  const bundle = decodeBundle(fixture);
  const clean = await checkBundle(bundle, now);
  const ok = verdictLine(clean);
  assert.equal(ok.ok, true);
  assert.match(ok.message, /matches the sealed chain/);

  const tampered = await checkBundle(decodeBundle(fixture.replace('"value":-3.25', '"value":12.5')), now);
  const bad = verdictLine(tampered);
  assert.equal(bad.ok, false);
  assert.match(bad.message, /changed after it was sealed|do not rely/i);
});

test("renderReportBody prints the sample's findings, seal head and a green banner", async () => {
  const bundle = decodeBundle(fixture);
  const checks = await checkBundle(bundle, now);
  const html = renderReportBody(bundle, checks, new Date(now));
  assert.match(html, /banner ok/);
  assert.match(html, /matches the sealed chain/);
  assert.match(html, /Hollow tile/);
  assert.match(html, /Floor slope/);
  assert.match(html, /Crack/);
  assert.match(html, /92\.3% hollow probability/);
  assert.match(html, /-3\.25 mm\/m fall/);
  assert.match(html, /1\.44 mm wide/);
  assert.match(html, /iQOO 16/);
  assert.match(html, /5722680345a75058/); // seal head short prefix as shown on the page
  assert.match(html, /Bathroom/);
  // Must escape, never leak raw angle brackets.
  assert.ok(!html.includes("<script"));
});

test("renderReportBody flips to a red banner for a tampered report", async () => {
  const bundle = decodeBundle(fixture.replace('"value":-3.25', '"value":12.5'));
  const checks = await checkBundle(bundle, now);
  const html = renderReportBody(bundle, checks, new Date(now));
  assert.match(html, /banner bad/);
  assert.match(html, /do not rely on this printed copy|changed after it was sealed/i);
});
