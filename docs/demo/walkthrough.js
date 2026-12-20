// A guided, self-running tour of the report verifier. It loads a real sealed
// report, shows every check passing, edits one record, and shows the seal catch
// it. The verification is the genuine one from bundle.js, not a mock, so the
// tour proves exactly what the full verifier does.
import { checkBundle, decodeBundle } from "./bundle.js";

export const SAMPLE_URL = "demo/test/fixtures/report.thattu.json";

// The narrated beats, kept as data so the page and the test agree on order and wording.
export const WALKTHROUGH_STEPS = [
  {
    id: "load",
    title: "1. Open a sealed report",
    caption:
      "A real .thattu.json straight from the app's evidence vault. Nothing is uploaded; every check runs here in your browser.",
  },
  {
    id: "verify",
    title: "2. Every check passes",
    caption:
      "Chain, seal, hardware key and clock all hold. These records are exactly what the phone sealed.",
  },
  {
    id: "tamper",
    title: "3. A builder edits one number",
    caption:
      "We quietly change a single measurement, the way a doctored handover report might be altered after the fact.",
  },
  {
    id: "broken",
    title: "4. The seal catches it",
    caption:
      "The hash chain breaks at the edited record and the whole report is flagged. One changed digit is enough.",
  },
  {
    id: "done",
    title: "5. Proof you can hand a judge",
    caption:
      "That is the whole guarantee: a report either verifies untouched, or it does not verify at all.",
  },
];

// Mirror of the verifier's own tamper: shift one measurement so the record no
// longer hashes to its place in the chain. Pure, so the test can assert it breaks.
export function tamperReport(text) {
  const root = JSON.parse(text);
  const r = root.records.find((x) => x.measurement) || root.records[0];
  if (r.measurement) r.measurement.value = Number((r.measurement.value * 0.25).toFixed(3));
  else r.room = `${r.room} (edited)`;
  return JSON.stringify(root);
}

// Runs the four checks and folds them into the small verdict the page renders
// and the test asserts on.
export async function verdict(text, now) {
  const bundle = decodeBundle(text);
  if (!bundle) return { valid: false, intact: false, firstBrokenLink: null, records: 0, rows: [] };
  const c = now === undefined ? await checkBundle(bundle) : await checkBundle(bundle, now);
  const rows = [
    { name: "Chain", ok: c.firstBrokenLink === null },
    { name: "Seal", ok: c.sealValid && c.headMatches },
    { name: "Hardware key", ok: c.attestation ? c.attestation.trustworthy : null },
    { name: "Clock", ok: c.clockIssues.length === 0 },
  ];
  return { valid: true, intact: c.intact, firstBrokenLink: c.firstBrokenLink, records: c.records, rows };
}

// Everything below only runs in a browser, on the walkthrough page.
function runPage() {
  const el = (id) => document.getElementById(id);
  const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

  function setStep(step, n) {
    el("wt-step").textContent = `Step ${n + 1} of ${WALKTHROUGH_STEPS.length}`;
    el("wt-title").textContent = step.title;
    el("wt-caption").textContent = step.caption;
    el("wt-progress").style.width = `${(n / (WALKTHROUGH_STEPS.length - 1)) * 100}%`;
  }

  function renderVerdict(v) {
    const banner = el("wt-verdict");
    banner.hidden = false;
    banner.className = `status ${v.intact ? "ok" : "bad"}`;
    banner.textContent = v.intact
      ? "Report intact. These records are exactly what the phone sealed."
      : "Report has been tampered with. Do not rely on it.";
    const checks = el("wt-checks");
    checks.hidden = false;
    checks.innerHTML = "";
    for (const r of v.rows) {
      const li = document.createElement("li");
      li.className = r.ok === null ? "neutral" : r.ok ? "ok" : "bad";
      li.innerHTML = `<span class="mark"></span> <b></b>`;
      li.querySelector(".mark").textContent = r.ok === null ? "–" : r.ok ? "✓" : "✗";
      li.querySelector("b").textContent = r.name;
      checks.append(li);
    }
  }

  function renderRecords(text, brokenFrom) {
    const bundle = decodeBundle(text);
    const list = el("wt-records");
    list.innerHTML = "";
    if (!bundle) {
      list.hidden = true;
      return;
    }
    bundle.records.forEach((r, i) => {
      const li = document.createElement("li");
      if (brokenFrom !== null && brokenFrom !== undefined && i >= brokenFrom) li.className = "broken";
      const m = r.measurement ? ` · ${r.measurement.value} ${r.measurement.unit}` : "";
      li.textContent = `${r.capturedAt.replace("T", " ").replace("Z", " UTC")} · ${r.kind} · ${r.room} · ${r.location}${m}`;
      list.append(li);
    });
    list.hidden = false;
  }

  async function run(opts = {}) {
    const fast = opts.fast || new URLSearchParams(location.search).has("fast");
    const beat = fast ? 60 : 1000;
    el("wt-done").hidden = true;
    window.__walkthroughStates = [];

    const sample = await (await fetch(SAMPLE_URL)).text();
    const tampered = tamperReport(sample);
    const clean = await verdict(sample);
    const broken = await verdict(tampered);
    const steps = WALKTHROUGH_STEPS;

    setStep(steps[0], 0);
    el("wt-verdict").hidden = true;
    el("wt-checks").hidden = true;
    renderRecords(sample, null);
    window.__walkthroughStates.push({ step: "load" });
    await wait(beat * 5);

    setStep(steps[1], 1);
    renderVerdict(clean);
    window.__walkthroughStates.push({ step: "verify", intact: clean.intact });
    await wait(beat * 14);

    setStep(steps[2], 2);
    window.__walkthroughStates.push({ step: "tamper" });
    await wait(beat * 5);

    setStep(steps[3], 3);
    renderVerdict(broken);
    renderRecords(tampered, broken.firstBrokenLink);
    window.__walkthroughStates.push({ step: "broken", intact: broken.intact });
    await wait(beat * 16);

    setStep(steps[4], 4);
    el("wt-done").hidden = false;
    window.__walkthroughStates.push({ step: "done" });
    return window.__walkthroughStates;
  }

  const replay = el("wt-replay");
  if (replay) replay.addEventListener("click", () => run());
  window.runWalkthrough = run;
  run();
}

if (typeof document !== "undefined" && document.getElementById("stage")) {
  runPage();
}
