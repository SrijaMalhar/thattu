// The blind 3x3 board on the live demo, run 200 times end to end: 3 calibration taps on a solid
// tile, then one tap on each of the 9 tiles, 2 of them over voids. The README's headline claim
// ("2 of 2 hollow tiles found") comes from this test, so it is measured, not asserted by hand.
import test from "node:test";
import assert from "node:assert/strict";
import { SAMPLE_RATE, assessTap, extractFeatures, rng, solidReference, synth } from "../dsp.js";

export function runBoards(boards = 200, seed = 2026) {
  const rand = rng(seed);
  const feat = (kind) => {
    const { window, onset } = synth.withNoise(synth.varied(kind, rand), rand, 0.002);
    return extractFeatures(window, SAMPLE_RATE, onset);
  };
  let voidsFound = 0;
  let voids = 0;
  let falseAlarms = 0;
  let boardsPerfect = 0;
  for (let b = 0; b < boards; b++) {
    const ref = solidReference([0, 1, 2].map(() => feat("solid")));
    const holes = new Set();
    while (holes.size < 2) holes.add(Math.floor(rand() * 9));
    let found = 0;
    let alarms = 0;
    for (let t = 0; t < 9; t++) {
      const hollow = holes.has(t);
      const verdict = assessTap(ref, feat(hollow ? "hollow" : "solid")).verdict;
      if (hollow && verdict === "HOLLOW") found++;
      if (!hollow && verdict === "HOLLOW") alarms++;
    }
    voids += 2;
    voidsFound += found;
    falseAlarms += alarms;
    if (found === 2 && alarms === 0) boardsPerfect++;
  }
  return { boards, voids, voidsFound, falseAlarms, boardsPerfect };
}

test("blind board: every hollow tile found, false alarms under 1 in 200 solid taps", () => {
  const r = runBoards();
  // Measured: 400 of 400 voids found, 6 false alarms in 1,400 solid taps, 194 of 200 boards perfect.
  assert.equal(r.voidsFound, r.voids, JSON.stringify(r));
  assert.ok(r.falseAlarms <= 7, JSON.stringify(r));
  assert.ok(r.boardsPerfect >= 190, JSON.stringify(r));
});
