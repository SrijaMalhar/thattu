// Run with: node --test docs/demo/test
import { test } from "node:test";
import assert from "node:assert/strict";
import { SAMPLE_RATE, TapDetector, assessTap, extractFeatures, fft, rng, solidReference, synth } from "../dsp.js";

const close = (a, b, eps, msg) => assert.ok(Math.abs(a - b) <= eps, `${msg}: ${a} vs ${b}`);

test("fft puts a pure tone in its bin", () => {
  const n = 256, bin = 19;
  const re = Float64Array.from({ length: n }, (_, i) => Math.cos((2 * Math.PI * bin * i) / n));
  const im = new Float64Array(n);
  fft(re, im);
  close(Math.hypot(re[bin], im[bin]), n / 2, 1e-9, "magnitude");
});

test("features match the Kotlin app on the reference taps", () => {
  // Values printed by core/.../TapFeatureExtractor for SyntheticTaps.solid() and hollow().
  const s = extractFeatures(synth.solid(), SAMPLE_RATE, 0);
  const h = extractFeatures(synth.hollow(), SAMPLE_RATE, 0);
  close(s.centroidHz, 3276.471, 0.001, "solid centroid");
  close(s.peakHz, 2800.781, 0.001, "solid peak");
  assert.equal(s.decayMs, 6);
  close(h.centroidHz, 819.253, 0.001, "hollow centroid");
  close(h.lowBandRatio, 0.785855, 1e-6, "hollow low ratio");
  assert.equal(h.decayMs, 33);
});

test("detector finds each tap once in a recording", () => {
  const rand = rng(3);
  const total = new Float32Array(SAMPLE_RATE * 2);
  const noise = synth.withNoise(new Float32Array(total.length - 480), rand).window;
  total.set(noise.subarray(0, total.length));
  for (const [ms, tap] of [[300, synth.solid()], [900, synth.hollow(0.5, 200)], [1500, synth.solid(0.2)]]) {
    const at = (SAMPLE_RATE * ms) / 1000;
    for (let i = 0; i < tap.length; i++) total[at + i] += tap[i];
  }
  const onsets = new TapDetector(SAMPLE_RATE).detect(total);
  assert.equal(onsets.length, 3);
});

test("scorer separates solid and hollow after calibration", () => {
  const rand = rng(11);
  const feat = (tap) => { const { window, onset } = synth.withNoise(tap, rand); return extractFeatures(window, SAMPLE_RATE, onset); };
  const fixedRef = solidReference([0.45, 0.5, 0.55, 0.6].map((a) => feat(synth.solid(a))));
  assert.equal(assessTap(fixedRef, feat(synth.solid(0.4))).verdict, "SOLID");
  assert.equal(assessTap(fixedRef, feat(synth.hollow(0.4))).verdict, "HOLLOW");

  // Calibrate on the same floor, as the demo board does, then score varied taps.
  const ref = solidReference(Array.from({ length: 5 }, () => feat(synth.varied("solid", rand))));
  let correct = 0;
  let flipped = 0;
  for (let i = 0; i < 100; i++) {
    const kind = i % 2 ? "hollow" : "solid";
    const v = assessTap(ref, feat(synth.varied(kind, rand))).verdict;
    if (v === kind.toUpperCase()) correct++;
    if ((kind === "solid" && v === "HOLLOW") || (kind === "hollow" && v === "SOLID")) flipped++;
  }
  assert.equal(flipped, 0, "no tile may be called the opposite of what it is");
  assert.ok(correct >= 90, `varied taps correct: ${correct}/100`);
});
