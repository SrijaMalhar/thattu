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
