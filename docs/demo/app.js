import { SAMPLE_RATE, TapDetector, assessTap, extractFeatures, rng, solidReference, synth } from "./dsp.js";
import { EvidenceChain, fromQrPayload, hashRecord, newSigningKey, seal, sealMatches, sha256Hex, toQrPayload } from "./evidence.js";
import { drainCheck, fromGravity, fromReversal, simulatedGravity } from "./slope.js";
import { daysLeft, isWithinLiability, liabilityEndsOn, repairDueOn, stage } from "./rera.js";

const $ = (id) => document.getElementById(id);
const APP_VERSION = "web-demo-0.1";
const ROWS = ["A", "B", "C"];
const TILES = ROWS.flatMap((r) => [1, 2, 3].map((c) => `${r}${c}`));

// ---------- Tabs ----------

document.querySelectorAll(".tabs button").forEach((tab) => {
  tab.addEventListener("click", () => {
    document.querySelectorAll(".tabs button").forEach((t) => t.setAttribute("aria-selected", String(t === tab)));
    document.querySelectorAll(".panel").forEach((p) => (p.hidden = p.id !== `tab-${tab.dataset.tab}`));
    if (tab.dataset.tab === "vault") renderVault();
    if (tab.dataset.tab === "rera") renderClock();
  });
});

// ---------- Evidence shared by every test ----------

const chain = new EvidenceChain();
let sealed = null;

async function record(fields) {
  await chain.append({
    id: `${fields.kind.toLowerCase()}-${chain.records.length + 1}`,
    capturedAt: new Date().toISOString().replace(/\.\d+Z$/, "Z"),
    calibration: null,
    mediaSha256: [],
    device: "browser",
    appVersion: APP_VERSION,
    ...fields,
  });
  sealed = null;
  $("vault-count").textContent = chain.records.length;
}

const pcmHash = (samples) => sha256Hex(new Uint8Array(samples.buffer, samples.byteOffset, samples.byteLength));

// ---------- Tap test: board, calibration and simulated taps ----------

let mode = "sim";
let reference = null;
let refTaps = [];
let rand = rng((Date.now() ^ 0x9e3779b9) >>> 0);
let voids = new Set();
let results = {};
let selected = "A1";
let playback = null;

function newBoard() {
  voids = new Set();
  while (voids.size < 2) voids.add(TILES[Math.floor(rand() * TILES.length)]);
  results = {};
  $("tap-result").hidden = true;
  renderBoard(false);
}

function renderBoard(reveal) {
  const board = $("board");
  board.innerHTML = "";
  for (const label of TILES) {
    const a = results[label];
    const b = document.createElement("button");
    b.className = "tile" + (a ? ` ${a.verdict}` : "") + (reveal && voids.has(label) ? " void" : "");
    if (mode === "mic" && label === selected) b.classList.add("selected");
    b.innerHTML = `${label}${a ? `<small>${Math.round(a.hollowProbability * 100)}% hollow</small>` : ""}`;
    b.setAttribute("aria-label", a ? `Tile ${label}: ${a.verdict.toLowerCase()}` : `Tile ${label}: not tested`);
    b.addEventListener("click", () => onTile(label, b));
    board.appendChild(b);
  }
}

function play(samples) {
  try {
    playback ??= new AudioContext();
    const buf = playback.createBuffer(1, samples.length, SAMPLE_RATE);
    buf.copyToChannel(samples, 0);
    const src = playback.createBufferSource();
    src.buffer = buf;
    src.connect(playback.destination);
    src.start();
  } catch {
    // Sound is a nicety; the analysis does not depend on it.
  }
}

function simulatedTap(kind) {
  const tap = synth.varied(kind, rand);
  play(tap);
  return synth.withNoise(tap, rand, 0.002);
}

function setCalibrated() {
  reference = solidReference(refTaps);
  $("calib-status").textContent = `calibrated on ${refTaps.length} taps`;
  $("calib-status").className = "verdict SOLID";
}

async function calibrateSim() {
  refTaps = [];
  for (let i = 0; i < 3; i++) {
    const { window, onset } = simulatedTap("solid");
    refTaps.push(extractFeatures(window, SAMPLE_RATE, onset));
    $("calib-status").textContent = `reference tap ${i + 1} of 3`;
    await new Promise((r) => setTimeout(r, 280));
  }
  setCalibrated();
}

async function analyse(window, onset, rate, label, method) {
  if (!reference) {
    $("calib-status").textContent = "calibrate first";
    $("calib-status").className = "verdict bad";
    return;
  }
  const f = extractFeatures(window, rate, onset);
  const a = assessTap(reference, f);
  results[label] = a;
  renderBoard(false);
  showResult(label, f, a, window, onset);
  await record({
    room: "Demo board",
    location: `Tile ${label}`,
    kind: "TAP",
    measurement: { value: a.hollowProbability, unit: "p_hollow" },
    method,
    calibration: `${refTaps.length} taps on a solid reference tile`,
    measurementConfidence: a.measurementConfidence,
    defectConfidence: a.hollowProbability,
    mediaSha256: [await pcmHash(window)],
  });
}

function onTile(label, el) {
  el.classList.add("ping");
  if (mode === "sim") {
    const { window, onset } = simulatedTap(voids.has(label) ? "hollow" : "solid");
    analyse(window, onset, SAMPLE_RATE, label, "simulated tap, synthetic audio");
  } else {
    selected = label;
    renderBoard(false);
  }
}

// ---------- Result card ----------

const pct = (x) => `${Math.round(x * 100)}%`;

function showResult(label, f, a, window, onset) {
  $("tap-result").hidden = false;
  $("r-tile").textContent = `Tile ${label}`;
  $("r-verdict").textContent = a.verdict === "RETAKE" ? "RETAKE: tap again, louder" : a.verdict;
  $("r-verdict").className = `verdict ${a.verdict}`;
  $("r-p").style.width = pct(a.hollowProbability);
  $("r-p-v").textContent = pct(a.hollowProbability);
  $("r-m").style.width = pct(a.measurementConfidence);
  $("r-m-v").textContent = pct(a.measurementConfidence);
  $("f-centroid").textContent = `${Math.round(f.centroidHz)} Hz`;
  $("f-low").textContent = pct(f.lowBandRatio);
  $("f-decay").textContent = `${f.decayMs.toFixed(0)} ms`;
  $("f-snr").textContent = `${f.snrDb.toFixed(0)} dB`;
  drawWave(window, onset, a.verdict);
}

function drawWave(window, onset, verdict) {
  const c = $("wave");
  const g = c.getContext("2d");
  const w = c.width, h = c.height;
  g.clearRect(0, 0, w, h);
  g.strokeStyle = "rgba(169,201,195,.25)";
  g.beginPath(); g.moveTo(0, h / 2); g.lineTo(w, h / 2); g.stroke();
  let peak = 1e-6;
  for (const v of window) peak = Math.max(peak, Math.abs(v));
  const colours = { SOLID: "#22c55e", HOLLOW: "#ef4444", UNCERTAIN: "#eab308", RETAKE: "#94a3b8" };
  g.strokeStyle = colours[verdict] || "#2bb5a3";
  g.lineWidth = 1.5;
  g.beginPath();
  const step = window.length / w;
  for (let x = 0; x < w; x++) {
    let lo = 0, hi = 0;
    for (let i = Math.floor(x * step); i < Math.floor((x + 1) * step); i++) { lo = Math.min(lo, window[i]); hi = Math.max(hi, window[i]); }
    g.moveTo(x, h / 2 - (hi / peak) * (h / 2 - 4));
    g.lineTo(x, h / 2 - (lo / peak) * (h / 2 - 4));
  }
  g.stroke();
  g.strokeStyle = "#f5b700";
  g.setLineDash([4, 4]);
  g.beginPath(); g.moveTo((onset / window.length) * w, 0); g.lineTo((onset / window.length) * w, h); g.stroke();
  g.setLineDash([]);
}

$("calibrate").addEventListener("click", () => (mode === "sim" ? calibrateSim() : startMicCalibration()));
$("reveal").addEventListener("click", () => renderBoard(true));
$("new-board").addEventListener("click", newBoard);
newBoard();
