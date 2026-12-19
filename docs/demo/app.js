import { SAMPLE_RATE, TapDetector, assessTap, extractFeatures, rng, solidReference, synth } from "./dsp.js";
import { EvidenceChain, fromQrPayload, hashRecord, newSigningKey, seal, sealMatches, sha256Hex, toQrPayload } from "./evidence.js";
import { drainCheck, fromGravity, fromReversal, simulatedGravity } from "./slope.js";
import { daysLeft, isWithinLiability, liabilityEndsOn, repairDueOn, stage } from "./rera.js";
import { PondingTracker, crackCategory, grayImage, measureCrack, parityFloor, scaleFromLength, segmentCrack } from "./vision.js";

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

// ---------- Tap test: real microphone ----------

let mic = null;
let micCalibrating = 0;
const PRE_MS = 10;
const POST_MS = 80;

async function enableMic() {
  const stream = await navigator.mediaDevices.getUserMedia({
    audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false },
  });
  let ctx;
  try { ctx = new AudioContext({ sampleRate: SAMPLE_RATE }); } catch { ctx = new AudioContext(); }
  const rate = ctx.sampleRate;
  const source = ctx.createMediaStreamSource(stream);
  const node = ctx.createScriptProcessor(2048, 1, 1);
  const detector = new TapDetector(rate);
  const history = new Float32Array(rate);
  const pre = Math.floor((rate * PRE_MS) / 1000);
  const post = Math.floor((rate * POST_MS) / 1000);
  const pending = [];
  let total = 0;

  const read = (from, to) => {
    const out = new Float32Array(to - from);
    for (let i = from; i < to; i++) out[i - from] = history[i % history.length];
    return out;
  };

  node.onaudioprocess = (e) => {
    const chunk = new Float32Array(e.inputBuffer.getChannelData(0));
    for (let i = 0; i < chunk.length; i++) history[(total + i) % history.length] = chunk[i];
    total += chunk.length;
    pending.push(...detector.process(chunk));
    while (pending.length && total >= pending[0] + post) {
      const onset = pending.shift();
      const from = Math.max(onset - pre, total - history.length);
      onMicTap(read(from, onset + post), onset - from, rate);
    }
  };
  source.connect(node);
  node.connect(ctx.destination);
  mic = { ctx, stream, node, rate };
}

function stopMic() {
  if (!mic) return;
  mic.node.disconnect();
  mic.stream.getTracks().forEach((t) => t.stop());
  mic.ctx.close();
  mic = null;
}

function startMicCalibration() {
  refTaps = [];
  reference = null;
  micCalibrating = 3;
  $("calib-status").textContent = "tap a spot you know is solid, 3 times";
  $("calib-status").className = "muted";
}

function onMicTap(window, onset, rate) {
  if (micCalibrating > 0) {
    refTaps.push(extractFeatures(window, rate, onset));
    micCalibrating--;
    if (micCalibrating === 0) setCalibrated();
    else $("calib-status").textContent = `reference tap ${refTaps.length} of 3 heard`;
    return;
  }
  const label = selected;
  analyse(window, onset, rate, label, "microphone tap");
  const next = TILES.find((t) => !results[t] && t !== label);
  if (next) selected = next;
}

async function setMode(next) {
  if (next === mode) return;
  $("mode-sim").classList.toggle("on", next === "sim");
  $("mode-mic").classList.toggle("on", next === "mic");
  reference = null;
  refTaps = [];
  results = {};
  $("calib-status").textContent = "not calibrated";
  $("calib-status").className = "muted";
  if (next === "mic") {
    try {
      await enableMic();
      mode = "mic";
      $("mode-note").textContent =
        "Listening. Calibrate on a spot you know is solid, then select a tile and tap the real floor with a coin. The heat-map fills in as you go.";
    } catch {
      $("mode-sim").classList.add("on");
      $("mode-mic").classList.remove("on");
      $("mode-note").textContent = "The microphone isn't available here (permission or browser). The simulated board still runs the same analysis.";
      return;
    }
  } else {
    stopMic();
    mode = "sim";
    $("mode-note").textContent = "Simulated taps use synthetic tile sounds, analysed exactly as the app analyses a real tap.";
  }
  newBoard();
}

$("mode-sim").addEventListener("click", () => setMode("sim"));
$("mode-mic").addEventListener("click", () => setMode("mic"));

// ---------- Floor slope ----------

let useSensor = false;
let latest = null;
let flip = 1;
let firstReading = null;

function onMotion(e) {
  const a = e.accelerationIncludingGravity;
  if (!a || a.x == null || a.z == null) return;
  if (!useSensor && Math.abs(Math.hypot(a.x, a.y, a.z) - 9.81) < 1.5) {
    useSensor = true;
    showSlopeMode();
  }
  latest = { x: a.x, y: a.y, z: a.z };
  if (useSensor && latest.z !== 0) {
    flip = latest.z < 0 ? -1 : 1; // some browsers report the opposite sign
    const r = fromGravity([{ x: flip * latest.x, y: flip * latest.y, z: flip * latest.z }]);
    $("live-tilt").textContent = `Live: ${r.tiltDeg.toFixed(2)}° from level`;
  }
}

function showSlopeMode() {
  $("sim-controls").hidden = useSensor;
  $("sensor-note").textContent = useSensor
    ? "Using your phone's motion sensor."
    : "No motion sensor found, so this is a simulator. Open the page on a phone to measure a real floor.";
}

async function collect(turned) {
  if (!useSensor) {
    const tilt = Number($("sim-tilt").value);
    const dir = Number($("sim-dir").value) + (turned ? 180 : 0);
    const bias = $("sim-bias").checked ? { x: 0.06, y: -0.04 } : { x: 0, y: 0 };
    return Array.from({ length: 60 }, () => {
      const g = simulatedGravity(tilt, dir, bias);
      return { x: g.x + (rand() - 0.5) * 0.01, y: g.y + (rand() - 0.5) * 0.01, z: g.z };
    });
  }
  const samples = [];
  const take = (e) => {
    const a = e.accelerationIncludingGravity;
    if (a && a.x != null) samples.push({ x: flip * a.x, y: flip * a.y, z: flip * a.z });
  };
  window.addEventListener("devicemotion", take);
  await new Promise((r) => setTimeout(r, 1500));
  window.removeEventListener("devicemotion", take);
  return samples.length ? samples : [{ x: flip * latest.x, y: flip * latest.y, z: flip * latest.z }];
}

async function askMotionPermission() {
  if (typeof DeviceMotionEvent !== "undefined" && typeof DeviceMotionEvent.requestPermission === "function") {
    try { await DeviceMotionEvent.requestPermission(); } catch { /* falls back to the simulator */ }
  }
}

$("read-1").addEventListener("click", async () => {
  await askMotionPermission();
  $("read-1").textContent = "Reading…";
  firstReading = await collect(false);
  $("read-1").textContent = "Reading 1 ✓";
  $("read-2").disabled = false;
});

$("read-2").addEventListener("click", async () => {
  $("read-2").textContent = "Reading…";
  const second = await collect(true);
  $("read-2").textContent = "Reading 2 · turned 180°";
  const naive = fromGravity(firstReading);
  const r = fromReversal(firstReading, second);
  const d = drainCheck(r, 0);
  $("slope-result").hidden = false;
  $("s-fall").textContent = r.fallMmPerM.toFixed(1);
  $("s-tilt").textContent = `${r.tiltDeg.toFixed(2)}°`;
  $("s-drain").textContent = `${d.fallTowardDrainMmPerM.toFixed(1)} mm/m (need ${d.minimumMmPerM})`;
  $("s-verdict").textContent = { DRAINS: "Drains", TOO_FLAT: "Too flat to drain", FALLS_AWAY: "Falls away from the drain" }[d.verdict];
  $("s-verdict").className = `verdict ${d.verdict}`;
  $("s-compare").textContent = `Without the 180° turn the phone would have read ${naive.fallMmPerM.toFixed(1)} mm/m.`;
  $("arrow-g").style.transform = `rotate(${r.downhillDeg}deg)`;
  $("read-1").textContent = "Reading 1";
  $("read-2").disabled = true;
  await record({
    room: "Demo bathroom",
    location: "Floor by the drain",
    kind: "DRAIN",
    measurement: { value: d.fallTowardDrainMmPerM, unit: "mm/m" },
    method: useSensor ? "gravity sensor, 180-degree reversal" : "slope simulator, 180-degree reversal",
    calibration: "180-degree reversal",
    measurementConfidence: r.stability,
    defectConfidence: d.verdict === "DRAINS" ? 0.1 : d.verdict === "TOO_FLAT" ? 0.6 : 0.9,
  });
});

for (const id of ["sim-tilt", "sim-dir"]) {
  $(id).addEventListener("input", () => {
    $("sim-tilt-v").textContent = `${Number($("sim-tilt").value).toFixed(2)}°`;
    $("sim-dir-v").textContent = `${$("sim-dir").value}°`;
  });
}
window.addEventListener("devicemotion", onMotion);
showSlopeMode();

// ---------- Crack width ----------

const COIN_MM = 23; // a ₹5 coin
let wallSeed = 1;

/** A wall photo: plaster texture, a slightly wavy crack, and a bright coin of known size. */
function wallScene() {
  const w = 320, h = 240, r = rng(wallSeed);
  const img = grayImage(w, h);
  const width = Number($("ck-width").value);
  const angle = (Number($("ck-angle").value) * Math.PI) / 180;
  const coin = Number($("ck-coin").value);
  const cx = 150, cy = 120, half = 125;
  const ux = Math.cos(angle), uy = Math.sin(angle);
  const wobble = [r() * 6.28, r() * 6.28];
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    let v = 188 + Math.floor(x / 60) + Math.round((r() - 0.5) * 8);
    const along = (x - cx) * ux + (y - cy) * uy;
    const across = -(x - cx) * uy + (y - cy) * ux - 4 * Math.sin(along / 23 + wobble[0]) - 2 * Math.sin(along / 9 + wobble[1]);
    const local = width * (0.75 + 0.25 * Math.cos(along / 40 + wobble[1]));
    if (Math.abs(along) <= half && Math.abs(across) <= local / 2) v = 72 + Math.round(r() * 10);
    if (Math.hypot(x - 62, y - 188) <= coin / 2) v = 232 - Math.round(Math.hypot(x - 62, y - 188) / 4);
    img.pixels[y * w + x] = v;
  }
  return { img, coin };
}

function drawGray(canvas, img, tint = null) {
  const g = canvas.getContext("2d");
  const data = g.createImageData(img.width, img.height);
  for (let i = 0; i < img.pixels.length; i++) {
    let rr = img.pixels[i], gg = rr, bb = rr;
    if (tint) {
      const t = tint(i);
      if (t) [rr, gg, bb] = [(rr + t[0]) / 2, (gg + t[1]) / 2, (bb + t[2]) / 2];
    }
    data.data.set([rr, gg, bb, 255], i * 4);
  }
  g.putImageData(data, 0, 0);
  return g;
}

let wall = null;

function showWall() {
  $("ck-width-v").textContent = `${$("ck-width").value} px`;
  $("ck-angle-v").textContent = `${$("ck-angle").value}°`;
  $("ck-coin-v").textContent = `${$("ck-coin").value} px`;
  wall = wallScene();
  drawGray($("ck-canvas"), wall.img);
  $("ck-result").hidden = true;
}

$("ck-measure").addEventListener("click", async () => {
  const { img, coin } = wall;
  const bits = segmentCrack(img);
  const canvas = $("ck-canvas");
  if (!bits) {
    drawGray(canvas, img);
    $("ck-result").hidden = false;
    $("ck-max").textContent = "–";
    $("ck-cat").textContent = "No crack found";
    $("ck-cat").className = "verdict RETAKE";
    $("ck-engineer").textContent = "";
    return;
  }
  const mmPerPixel = scaleFromLength(coin, COIN_MM);
  const m = measureCrack(bits, img.width, img.height, mmPerPixel);
  drawGray(canvas, img, (i) => (m.skeleton[i] ? [245, 183, 0] : bits[i] ? [239, 68, 68] : null));
  const g = canvas.getContext("2d");
  g.strokeStyle = "#2bb5a3";
  g.lineWidth = 2;
  g.beginPath();
  g.moveTo(62 - coin / 2, 188);
  g.lineTo(62 + coin / 2, 188);
  g.stroke();

  $("ck-result").hidden = false;
  $("ck-max").textContent = m.maxWidthMm.toFixed(2);
  $("ck-mean").textContent = `${m.meanWidthMm.toFixed(2)} mm`;
  $("ck-length").textContent = `${(m.lengthMm / 10).toFixed(1)} cm`;
  $("ck-scale").textContent = `${mmPerPixel.toFixed(3)} mm/px from the ${COIN_MM} mm coin`;
  $("ck-cat").textContent = `BRE 251: ${m.category.label}`;
  $("ck-cat").className = `verdict ${m.category.needsEngineer ? "bad" : m.maxWidthMm > 1 ? "TOO_FLAT" : "ok"}`;
  $("ck-engineer").textContent = m.category.needsEngineer ? "Get a structural engineer to look at this." : "";
  $("ck-conf").textContent = m.measurementConfidence < 0.5
    ? "The crack is only a pixel or two wide in this photo: move the camera closer for a reliable width."
    : `Measurement confidence ${Math.round(m.measurementConfidence * 100)}%.`;
  await record({
    room: "Demo hall",
    location: "Wall by the window",
    kind: "CRACK",
    measurement: { value: m.maxWidthMm, unit: "mm" },
    method: "camera, dark-region segmentation, chamfer distance and Zhang-Suen centre line",
    calibration: `${COIN_MM} mm coin across ${coin} px`,
    mediaSha256: [await sha256Hex(img.pixels)],
    measurementConfidence: m.measurementConfidence,
    defectConfidence: m.category.needsEngineer ? 0.9 : m.maxWidthMm >= 0.1 ? 0.6 : 0.1,
  });
});

$("ck-new").addEventListener("click", () => { wallSeed++; showWall(); });
for (const id of ["ck-width", "ck-angle", "ck-coin"]) $(id).addEventListener("input", showWall);
showWall();

// ---------- Ponding ----------

const PD_W = 200, PD_H = 160, DRAIN = { x: 170, y: 80 }, LOW_SPOT = { x: 80, y: 125 };
let pouring = false;

function floorFrame(frame, water, shift) {
  const img = parityFloor(PD_W, PD_H, frame, water);
  if (shift) for (let i = 0; i < img.pixels.length; i++) img.pixels[i] += shift;
  return img;
}

function drawFloor(img, wet) {
  const g = drawGray($("pd-canvas"), img, (i) => (wet && wet[i] ? [43, 181, 163] : null));
  g.strokeStyle = "#f97316";
  g.lineWidth = 2;
  g.beginPath();
  g.arc(DRAIN.x, DRAIN.y, 7, 0, Math.PI * 2);
  g.moveTo(DRAIN.x - 12, DRAIN.y); g.lineTo(DRAIN.x + 12, DRAIN.y);
  g.moveTo(DRAIN.x, DRAIN.y - 12); g.lineTo(DRAIN.x, DRAIN.y + 12);
  g.stroke();
}

const PD_LABEL = { SPREADING: "Still spreading", REACHES_DRAIN: "Reaches the drain", PONDS_AWAY: "Pools away from the drain" };
const compass = (deg) => ["up", "up-right", "right", "down-right", "down", "down-left", "left", "up-left"][Math.round(deg / 45) % 8];

$("pd-pour").addEventListener("click", async () => {
  if (pouring) return;
  pouring = true;
  $("pd-pour").disabled = true;
  $("pd-result").hidden = true;
  const toDrain = $("pd-dip").value === "drain";
  const shake = $("pd-shake").checked;
  const start = { x: 50, y: 50 };
  const target = toDrain ? DRAIN : LOW_SPOT;
  const dry = floorFrame(0, null, 0);
  const tracker = new PondingTracker(dry, DRAIN.x, DRAIN.y);
  drawFloor(dry, null);
  let s = null;
  for (let k = 1; k <= 60; k++) {
    const t = Math.min(1, k / 30);
    const water = { cx: start.x + (target.x - start.x) * t, cy: start.y + (target.y - start.y) * t, r: 6 + Math.min(k, 12) };
    const frame = floorFrame(k, water, shake ? Math.round(Math.sin(k / 3) * 6) : 0);
    s = tracker.update(frame);
    drawFloor(frame, tracker.wetMask);
    $("pd-live").textContent = `Frame ${s.frames} · ${(s.wetFraction * 100).toFixed(1)}% wet · ${s.gapToDrainPx === null ? "no water yet" : `${s.gapToDrainPx.toFixed(0)} px from the drain`}`;
    await new Promise((r) => setTimeout(r, 60));
    if (s.verdict !== "SPREADING") break;
  }
  $("pd-result").hidden = false;
  $("pd-verdict").textContent = PD_LABEL[s.verdict];
  $("pd-verdict").className = `verdict ${s.verdict}`;
  $("pd-detail").textContent = [
    s.flowDeg === null ? "The water did not move." : `The water ran ${compass(s.flowDeg)} on screen.`,
    s.verdict === "PONDS_AWAY" ? `It stopped ${s.gapToDrainPx.toFixed(0)} px short of the drain.` : "",
    `Measurement confidence ${Math.round(s.measurementConfidence * 100)}%${s.measurementConfidence < 0.9 ? ": the camera moved, so hold it steadier." : "."}`,
  ].filter(Boolean).join(" ");
  if (s.verdict !== "SPREADING") {
    await record({
      room: "Demo bathroom",
      location: "Floor by the drain",
      kind: "PONDING",
      measurement: { value: s.verdict === "PONDS_AWAY" ? 1 : 0, unit: "ponds" },
      method: "camera, wet area tracked against a dry-floor frame",
      calibration: "dry floor recorded before the pour",
      measurementConfidence: s.measurementConfidence,
      defectConfidence: s.verdict === "PONDS_AWAY" ? 0.9 : 0.1,
    });
  }
  pouring = false;
  $("pd-pour").disabled = false;
});

drawFloor(floorFrame(0, null, 0), null);

// ---------- Evidence vault ----------

let signingKey = null;

async function renderVault() {
  const list = $("records");
  list.innerHTML = "";
  $("no-records").hidden = chain.records.length > 0;
  const broken = await chain.firstBrokenLink();
  for (let i = 0; i < chain.records.length; i++) {
    const r = chain.records[i];
    const li = document.createElement("li");
    if (broken !== -1 && i >= broken) li.classList.add("broken");
    const value = r.measurement ? `${r.measurement.value.toFixed(r.measurement.unit === "p_hollow" ? 2 : 1)} ${r.measurement.unit}` : "";
    li.innerHTML =
      `<b>${r.kind}</b> · ${r.room} · ${r.location} · ${value}<br>` +
      `<code>prev ${r.previousHash.slice(0, 12)}… → hash ${(await hashRecord(r)).slice(0, 12)}…</code>`;
    list.appendChild(li);
  }
}

function showStatus(ok, text) {
  const s = $("verify-status");
  s.hidden = false;
  s.className = `status ${ok ? "ok" : "bad"}`;
  s.textContent = text;
}

$("seal").addEventListener("click", async () => {
  if (!chain.records.length) return showStatus(false, "Nothing to seal yet. Run a test first.");
  signingKey ??= await newSigningKey();
  sealed = await seal(chain, signingKey);
  const payload = toQrPayload(sealed);
  $("qr-wrap").hidden = false;
  $("qr").innerHTML = "";
  $("qr-text").textContent = payload;
  try {
    // qrcode-generator is loaded as a classic script and exposes a global.
    const qr = globalThis.qrcode(0, "L");
    qr.addData(payload);
    qr.make();
    $("qr").innerHTML = qr.createSvgTag(3, 2);
  } catch {
    $("qr").textContent = "QR code could not be drawn; the payload is shown alongside.";
  }
  showStatus(true, `Sealed ${chain.records.length} records. Head ${sealed.head.slice(0, 16)}…`);
  renderVault();
});

$("verify").addEventListener("click", async () => {
  if (!sealed) return showStatus(false, "Seal the report first.");
  const scanned = fromQrPayload($("qr-text").textContent);
  const broken = await chain.firstBrokenLink();
  if (scanned && (await sealMatches(scanned, chain))) showStatus(true, "Verified: signature valid and every record intact.");
  else if (broken !== -1) showStatus(false, `Tampering detected: record ${broken + 1} no longer links to the one before it.`);
  else showStatus(false, "Records changed after sealing: the chain no longer ends at the sealed hash.");
  renderVault();
});

$("tamper").addEventListener("click", () => {
  if (!chain.records.length) return showStatus(false, "Nothing to tamper with yet.");
  const i = 0;
  const r = chain.records[i];
  chain.records[i] = { ...r, defectConfidence: 0, measurement: r.measurement ? { ...r.measurement, value: 0 } : null };
  showStatus(false, `Record 1 was quietly edited to look harmless. Press Verify.`);
  renderVault();
});

$("clear").addEventListener("click", () => {
  chain.records = [];
  sealed = null;
  $("qr-wrap").hidden = true;
  $("verify-status").hidden = true;
  $("vault-count").textContent = "0";
  renderVault();
});

// ---------- RERA clock and drafted letters ----------

const todayIso = () => {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
};
const claim = { rescan: null, rescanOn: null };
const STAGE_TEXT = {
  OUTSIDE_LIABILITY: "Outside the 5-year window",
  AWAITING_REPAIR: "Builder still has time",
  RESCAN_DUE: "Re-scan due",
  FIXED: "Repair verified",
  ESCALATE: "Escalate to K-RERA",
};

function findings() {
  const lines = [];
  for (const r of chain.records) {
    if (r.kind === "TAP" && r.measurement && r.measurement.value >= 0.7) {
      lines.push(`Hollow-sounding tile: ${r.location}, ${r.room} (hollow probability ${Math.round(r.measurement.value * 100)}%).`);
    }
    if (r.kind === "DRAIN" && r.measurement && r.measurement.value < 10) {
      const v = r.measurement.value;
      lines.push(v < 0
        ? `Floor falls away from the drain: ${r.location}, ${r.room} (${Math.abs(v).toFixed(1)} mm per metre the wrong way).`
        : `Floor too flat to drain: ${r.location}, ${r.room} (${v.toFixed(1)} mm per metre toward the drain).`);
    }
    if (r.kind === "CRACK" && r.measurement && r.measurement.value >= 0.1) {
      const c = crackCategory(r.measurement.value);
      lines.push(`Crack: ${r.location}, ${r.room} (${r.measurement.value.toFixed(1)} mm at its widest, ${c.label.toLowerCase()}).`);
    }
    if (r.kind === "PONDING" && r.measurement && r.measurement.value >= 1) {
      lines.push(`Water pools instead of reaching the drain: ${r.location}, ${r.room}.`);
    }
  }
  return lines.length ? lines : ["[No defects recorded yet. Run a tap, slope, crack or ponding test first.]"];
}

async function letter(st, possession, served, due) {
  const list = findings().map((l, i) => `${i + 1}. ${l}`).join("\n");
  const head = chain.records.length ? (await chain.head()).slice(0, 32) + "…" : "[not sealed yet]";
  if (st === "ESCALATE") {
    $("letter-title").textContent = "Draft complaint to K-RERA";
    return `DRAFT COMPLAINT: Karnataka Real Estate Regulatory Authority

Complainant: [Your name], allottee of [Flat no.], [Project name, RERA reg. no.]
Respondent: [Promoter / builder name]

1. I took possession of the flat on ${possession}.
2. On ${served} I served a defect notice under Section 14(3) of the
   Real Estate (Regulation and Development) Act, 2016.
3. The 30-day period for rectification ended on ${due}. A re-scan on
   ${claim.rescanOn} found the defects still present.

Defects:
${list}

Evidence: signed inspection records from Thattu, evidence head ${head}.
The sealed report and its QR code are attached.

Relief sought: rectification of the defects, or compensation as
provided under Section 14(3).

[Your name] · [Phone] · [Email]

This draft is generated to help you; review it before filing. It is not legal advice.`;
  }
  $("letter-title").textContent = "Defect notice";
  return `To: [Promoter / builder name]
Project: [Project name], RERA registration [number]
Flat: [Flat no.]
Date: ${served}

Subject: Notice of defects under Section 14(3) of the Real Estate
(Regulation and Development) Act, 2016

I took possession of the above flat on ${possession}. An inspection
recorded the following defects:

${list}

Each finding was recorded with its time, location, method and a
SHA-256 hash, sealed under evidence head ${head}.

Under Section 14(3), I request that these defects be rectified free
of charge within 30 days, that is by ${due}.

[Your name] · [Phone] · [Email]`;
}

async function renderClock() {
  const possession = $("d-possession").value;
  const served = $("d-served").value;
  const today = $("d-today").value;
  if (!possession || !served || !today) return;
  const c = { possessionOn: possession, noticeServedOn: served, ...claim };
  const st = stage(c, today);
  const left = daysLeft(c, today);
  const due = repairDueOn(served);
  $("c-days").textContent = Math.abs(left);
  $("c-days-label").textContent = left >= 0 ? "days left for the builder" : "days past the deadline";
  $("c-due").textContent = due;
  $("c-stage").textContent = STAGE_TEXT[st];
  $("c-stage").className = `verdict ${st}`;
  $("c-progress").style.width = `${Math.min(Math.max((30 - left) / 30, 0), 1) * 100}%`;
  if (!isWithinLiability(possession, served)) {
    $("c-stage").title = `Liability ended on ${liabilityEndsOn(possession)}`;
  }
  $("letter").value = await letter(st, possession, served, due);
}

const t = todayIso();
$("d-today").value = t;
$("d-served").value = t;
$("d-possession").value = `${Number(t.slice(0, 4)) - 1}${t.slice(4)}`;
for (const id of ["d-possession", "d-served", "d-today"]) $(id).addEventListener("change", renderClock);
$("rescan-fixed").addEventListener("click", () => { claim.rescan = "FIXED"; claim.rescanOn = $("d-today").value; renderClock(); });
$("rescan-not").addEventListener("click", () => { claim.rescan = "NOT_FIXED"; claim.rescanOn = $("d-today").value; renderClock(); });
$("rescan-reset").addEventListener("click", () => { claim.rescan = null; claim.rescanOn = null; renderClock(); });
$("copy-letter").addEventListener("click", async () => {
  try {
    await navigator.clipboard.writeText($("letter").value);
    $("copy-letter").textContent = "Copied";
  } catch {
    $("letter").select();
  }
  setTimeout(() => ($("copy-letter").textContent = "Copy text"), 1500);
});
renderClock();
