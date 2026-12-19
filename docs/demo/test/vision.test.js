import { test } from "node:test";
import assert from "node:assert/strict";
import { PondingTracker, crackCategory, measureCrack, parityFloor, parityWall, scaleFromLength, segmentCrack } from "../vision.js";

const close = (a, b, eps, msg) => assert.ok(Math.abs(a - b) <= eps, `${msg}: ${a} vs ${b}`);

test("crack measurement matches the Kotlin app on the parity wall", () => {
  // Expected values from core/.../vision/VisionParityTest.kt on the same scene.
  const img = parityWall(160, 120, 20, 60, 140, 75, 5);
  const bits = segmentCrack(img);
  assert.ok(bits, "crack found");
  const m = measureCrack(bits, img.width, img.height, 0.25);
  assert.equal(m.crackPixels, 636);
  close(m.maxWidthMm, 1.2800571565843264, 1e-12, "max width");
  close(m.meanWidthMm, 1.2800571565843264, 1e-12, "mean width");
  close(m.lengthMm, 32.33335801548343, 1e-12, "length");
  assert.equal(m.measurementConfidence, 1);
  assert.equal(m.category.name, "SLIGHT");
});

test("ponding matches the Kotlin app: water that runs to the drain", () => {
  const t = new PondingTracker(parityFloor(200, 160), 170, 80);
  const runs = [];
  for (let k = 1; k <= 20; k++) runs.push(t.update(parityFloor(200, 160, k, { cx: 60 + Math.min(k, 16) * 6, cy: 80, r: 14 })));
  close(runs[0].wetFraction, 0.01915625, 1e-12, "wet fraction");
  assert.equal(runs[12].verdict, "SPREADING");
  close(runs[12].gapToDrainPx, 18, 1e-12, "gap");
  assert.equal(runs[13].verdict, "REACHES_DRAIN");
  close(runs.at(-1).flowDeg, 90, 1e-12, "flow");
});

test("ponding matches the Kotlin app: water that pools away from the drain", () => {
  const t = new PondingTracker(parityFloor(200, 160), 170, 130);
  const pools = [];
  for (let k = 1; k <= 24; k++) pools.push(t.update(parityFloor(200, 160, k, { cx: 60, cy: 50, r: 6 + Math.min(k, 8) * 2 })));
  close(pools[0].measurementConfidence, 0.88, 1e-12, "confidence");
  assert.equal(pools.findIndex((s) => s.settled) + 1, 19);
  assert.equal(pools.at(-1).verdict, "PONDS_AWAY");
  close(pools.at(-1).wetFraction, 0.04740625, 1e-12, "wet fraction");
  close(pools.at(-1).gapToDrainPx, 114.20157617125956, 1e-12, "gap");
});

test("a clean wall has no crack, and categories follow BRE 251", () => {
  const img = parityWall(160, 120, 0, 0, 1, 0, 0);
  assert.equal(segmentCrack(img), null);
  assert.equal(crackCategory(0.05).name, "NEGLIGIBLE");
  assert.equal(crackCategory(7).needsEngineer, true);
  close(scaleFromLength(100, 23), 0.23, 1e-12, "scale");
});
