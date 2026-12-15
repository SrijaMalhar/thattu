import { test } from "node:test";
import assert from "node:assert/strict";
import { drainCheck, fromGravity, fromReversal, simulatedGravity } from "../slope.js";

const close = (a, b, eps, msg) => assert.ok(Math.abs(a - b) <= eps, `${msg}: ${a} vs ${b}`);
const many = (v, n = 30) => Array.from({ length: n }, () => v);

test("one degree toward the top edge", () => {
  const r = fromGravity(many(simulatedGravity(1, 0)));
  close(r.tiltDeg, 1, 1e-9, "tilt");
  close(r.fallMmPerM, Math.tan(Math.PI / 180) * 1000, 1e-6, "fall");
  close(r.downhillDeg, 0, 1e-9, "direction");
});

test("reversal cancels a sensor offset", () => {
  const bias = { x: 0.05, y: -0.03 };
  const a = many(simulatedGravity(0.5, 0, bias));
  const b = many(simulatedGravity(0.5, 180, bias));
  close(fromReversal(a, b).tiltDeg, 0.5, 1e-6, "corrected tilt");
  assert.ok(Math.abs(fromGravity(a).tiltDeg - 0.5) > 0.1);
});

test("drain verdicts", () => {
  assert.equal(drainCheck(fromGravity(many(simulatedGravity(1, 0)))).verdict, "DRAINS");
  assert.equal(drainCheck(fromGravity(many(simulatedGravity(0.3, 0)))).verdict, "TOO_FLAT");
  assert.equal(drainCheck(fromGravity(many(simulatedGravity(1, 180)))).verdict, "FALLS_AWAY");
});
