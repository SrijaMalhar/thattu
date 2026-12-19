import { test } from "node:test";
import assert from "node:assert/strict";
import { societySummary } from "../society.js";

let n = 0;
const unit = { TAP: "p_hollow", DRAIN: "mm/m" };
const rec = (kind, value, location, day = 0) => ({
  id: `r${++n}`, capturedAt: new Date(Date.parse("2026-12-01T10:00:00Z") + day * 86400000).toISOString().replace(/\.000Z$/, "Z"),
  room: "Bathroom", location, kind, measurement: { value, unit: unit[kind] || "mm" }, defectConfidence: 0.5,
});

// Same scenario as SocietySummaryTest.kt.
const building = () => ({
  "A-101": [rec("DRAIN", 4, "Shower"), rec("TAP", 0.9, "Tile B2")],
  "A-102": [rec("DRAIN", 6, "Shower"), rec("TAP", 0.1, "Tile B2")],
  "A-201": [rec("DRAIN", -2, "Shower"), rec("CRACK", 6.5, "Hall wall")],
  "A-202": [rec("DRAIN", 14, "Shower"), rec("TAP", 0.95, "Tile A1"), rec("TAP", 0.05, "Tile A1", 40)],
  "A-301": [rec("DRAIN", 12, "Shower")],
});

test("society summary matches the kotlin core", () => {
  const s = societySummary(building(), { "A-102": false });
  assert.deepEqual(s.flats.map((f) => f.flat), ["A-201", "A-101", "A-102", "A-202", "A-301"]);
  assert.equal(s.flats[0].needsEngineer, true);
  assert.equal(s.flats.find((f) => f.flat === "A-202").defects.length, 0);
  assert.equal(s.flats.find((f) => f.flat === "A-102").intact, false);
  assert.equal(s.totalDefects, 4);
  assert.deepEqual(societySummary(building()).patterns, [{ kind: "DRAIN", flatsWithDefect: 3, flatsTested: 5, share: 0.6 }]);
});

test("a tampered report does not count toward a pattern", () => {
  assert.deepEqual(societySummary(building(), { "A-101": false }).patterns, []);
});

test("two flats are not a pattern", () => {
  const b = building();
  assert.deepEqual(societySummary({ "A-101": b["A-101"], "A-102": b["A-102"] }).patterns, []);
});
