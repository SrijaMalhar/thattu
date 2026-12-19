import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { WALKTHROUGH_STEPS, tamperReport, verdict } from "../walkthrough.js";

const here = new URL(".", import.meta.url);
const fixture = readFileSync(new URL("fixtures/report.thattu.json", here), "utf8");
const now = Date.parse("2026-12-20T12:00:00Z");

test("the tour verifies the sample report as intact", async () => {
  const v = await verdict(fixture, now);
  assert.equal(v.valid, true);
  assert.equal(v.intact, true);
  assert.equal(v.firstBrokenLink, null);
  assert.equal(v.records, 4);
  const byName = Object.fromEntries(v.rows.map((r) => [r.name, r.ok]));
  assert.equal(byName.Chain, true);
  assert.equal(byName.Seal, true);
  assert.equal(byName.Clock, true);
});

test("the tour's edit breaks the chain, exactly as the full verifier would", async () => {
  const v = await verdict(tamperReport(fixture), now);
  assert.equal(v.intact, false);
  assert.equal(typeof v.firstBrokenLink, "number");
  assert.ok(v.firstBrokenLink >= 0);
  const chain = v.rows.find((r) => r.name === "Chain");
  assert.equal(chain.ok, false);
});

test("the tour runs load, verify, tamper, broken, done in order", () => {
  assert.deepEqual(
    WALKTHROUGH_STEPS.map((s) => s.id),
    ["load", "verify", "tamper", "broken", "done"],
  );
});

test("every tour step carries a title and a caption", () => {
  for (const step of WALKTHROUGH_STEPS) {
    assert.ok(step.title && step.title.trim().length > 0, `step ${step.id} needs a title`);
    assert.ok(step.caption && step.caption.trim().length > 0, `step ${step.id} needs a caption`);
  }
});
