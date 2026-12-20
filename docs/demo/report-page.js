// A printable, buyer-ready version of a sealed Thattu report. The page loads a
// .thattu.json file, verifies it with the real checks from bundle.js, and lays
// the findings out in a clean document the buyer can print or save as a PDF
// (the browser's Save as PDF path, so no third-party library is needed).
//
// The verification is the same one the full verifier runs, and the banner at
// the top tells the reader whether the printable copy they are looking at still
// matches the signed chain. A tampered file prints a red banner, not a clean one.
import { checkBundle, decodeBundle } from "./bundle.js";

export const SAMPLE_URL = "demo/test/fixtures/report.thattu.json";

const FORMATTERS = {
  p_hollow: (v) => `${(v * 100).toFixed(1)}% hollow probability`,
  "mm/m": (v) => `${v.toFixed(2)} mm/m fall`,
  mm: (v) => `${v.toFixed(2)} mm wide`,
  clock_offset_s: (v) => `phone clock ${v >= 0 ? "ahead of" : "behind"} trusted time by ${Math.abs(v).toFixed(1)} s`,
};

export function formatMeasurement(record) {
  const m = record.measurement;
  if (!m) return "";
  const fn = FORMATTERS[m.unit];
  return fn ? fn(m.value) : `${m.value} ${m.unit}`;
}

const KIND_LABEL = {
  TAP: "Hollow tile",
  DRAIN: "Floor slope",
  CRACK: "Crack",
  PONDING: "Water ponding",
  NOTE: "Note",
};

// A finding is anything the buyer would hand the builder; a note is captured
// context (a trusted-time anchor, an observation) that supports the chain.
export function isFinding(record) {
  return record.kind !== "NOTE";
}

export function recordLabel(record) {
  return KIND_LABEL[record.kind] || record.kind;
}

/** Pure, testable summary of a decoded bundle. */
export function extractSummary(bundle) {
  const recs = bundle.records;
  const findings = recs.filter(isFinding);
  const notes = recs.filter((r) => !isFinding(r));
  const rooms = [...new Set(recs.map((r) => r.room).filter(Boolean))];
  const device = recs[0]?.device ?? "an Android phone";
  const appVersion = recs[0]?.appVersion ?? "";
  const first = recs[0]?.capturedAt ?? "";
  const last = recs[recs.length - 1]?.capturedAt ?? first;
  const mediaCount = recs.reduce((n, r) => n + ((r.mediaSha256 && r.mediaSha256.length) || 0), 0);
  const sealHead = bundle.seal?.head ?? "";
  return {
    sealHead,
    shortSeal: sealHead ? `${sealHead.slice(0, 16)}…${sealHead.slice(-8)}` : "",
    device,
    appVersion,
    first,
    last,
    rooms,
    recordCount: recs.length,
    findingCount: findings.length,
    noteCount: notes.length,
    mediaCount,
    findings,
    notes,
  };
}

/** Collapses checkBundle's details into the one-line banner the page shows. */
export function verdictLine(checks) {
  if (checks.intact) {
    return { ok: true, message: "This printed copy matches the sealed chain exactly. Nothing has been changed." };
  }
  if (!checks.sealValid) return { ok: false, message: "The seal on this report does not verify. Do not rely on this printed copy." };
  if (checks.firstBrokenLink !== null) return { ok: false, message: `This report was changed after it was sealed: the chain breaks at record ${checks.firstBrokenLink + 1}.` };
  if (!checks.headMatches) return { ok: false, message: "The records no longer hash to the head that was signed. Do not rely on this printed copy." };
  if (checks.clockIssues.length > 0) return { ok: false, message: "This report's clock has been tampered with. Do not rely on the dates in it." };
  return { ok: false, message: "This report did not fully verify. Do not rely on this printed copy." };
}

// Produces a printable HTML string from a verified bundle. Used by both the page
// renderer and the test, so the test exercises the same formatting the page uses.
export function renderReportBody(bundle, checks, now = new Date()) {
  const s = extractSummary(bundle);
  const v = verdictLine(checks);
  const printedAt = now.toISOString().replace("T", " ").slice(0, 16) + " UTC";
  const dateSpan = s.first === s.last
    ? fmtDate(s.first)
    : `${fmtDate(s.first)} to ${fmtDate(s.last)}`;

  const findingRows = s.findings.map((r, i) => {
    const measurement = formatMeasurement(r);
    const confidence = typeof r.defectConfidence === "number" ? ` · defect confidence ${(r.defectConfidence * 100).toFixed(0)}%` : "";
    return `
      <tr>
        <td class="n">${i + 1}</td>
        <td><b>${escape(recordLabel(r))}</b><div class="muted">${fmtDate(r.capturedAt)}</div></td>
        <td>${escape(r.room || "")}<div class="muted">${escape((r.location || "").replace(/\n/g, " · "))}</div></td>
        <td>${escape(measurement)}${confidence}</td>
      </tr>
    `;
  }).join("");

  const noteRows = s.notes.map((r) => `
      <li>${fmtDate(r.capturedAt)} · ${escape(recordLabel(r))} · ${escape(r.location || "")}${r.measurement ? ` · ${escape(formatMeasurement(r))}` : ""}</li>
  `).join("");

  return `
    <div class="banner ${v.ok ? "ok" : "bad"}">${escape(v.message)}</div>

    <section class="meta">
      <h2>Summary</h2>
      <dl>
        <dt>Captured on</dt><dd>${escape(s.device)}${s.appVersion ? `, Thattu ${escape(s.appVersion)}` : ""}</dd>
        <dt>Inspection date</dt><dd>${escape(dateSpan)}</dd>
        <dt>Rooms covered</dt><dd>${s.rooms.length ? s.rooms.map(escape).join(", ") : "no rooms named"}</dd>
        <dt>Findings</dt><dd>${s.findingCount} to review, ${s.noteCount} supporting note${s.noteCount === 1 ? "" : "s"}, ${s.mediaCount} photo${s.mediaCount === 1 ? "" : "s"} or recording${s.mediaCount === 1 ? "" : "s"}</dd>
        <dt>Seal head</dt><dd><code>${escape(s.shortSeal || "no seal")}</code></dd>
        <dt>Printed</dt><dd>${escape(printedAt)}</dd>
      </dl>
    </section>

    <section>
      <h2>Findings for review</h2>
      ${s.findings.length ? `
      <table class="findings">
        <thead><tr><th>#</th><th>Finding</th><th>Where</th><th>Measurement</th></tr></thead>
        <tbody>${findingRows}</tbody>
      </table>` : `<p class="muted">No findings in this report.</p>`}
    </section>

    ${s.notes.length ? `
    <section>
      <h2>Supporting notes</h2>
      <ol class="notes">${noteRows}</ol>
    </section>` : ""}

    <section>
      <h2>How to check this report yourself</h2>
      <p class="muted">Every finding is sealed into a hash chain, and the chain is signed with a key that lives inside the phone's secure hardware. To verify this printed copy against the original digital report, open <b>verify.html</b> in a browser and load the <code>.thattu.json</code> file; everything is checked locally, nothing is uploaded. The seal head above identifies the signed chain.</p>
    </section>
  `;
}

function fmtDate(iso) {
  if (!iso) return "";
  return iso.replace("T", " ").replace("Z", " UTC");
}

function escape(s) {
  return String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

// Browser runner.
if (typeof document !== "undefined" && document.getElementById("report-body")) {
  const $ = (id) => document.getElementById(id);
  const body = $("report-body");
  const status = $("report-status");

  async function render(text) {
    const bundle = decodeBundle(text);
    if (!bundle) {
      body.innerHTML = "";
      status.hidden = false;
      status.className = "status bad";
      status.textContent = "This is not a Thattu report file (thattu-report-1).";
      $("print-btn").disabled = true;
      return;
    }
    const checks = await checkBundle(bundle);
    body.innerHTML = renderReportBody(bundle, checks);
    status.hidden = true;
    $("print-btn").disabled = false;
  }

  $("file").addEventListener("change", async (e) => {
    const f = e.target.files[0];
    if (f) await render(await f.text());
  });
  $("sample").addEventListener("click", async () => {
    await render(await (await fetch(SAMPLE_URL)).text());
  });
  $("print-btn").addEventListener("click", () => window.print());

  // Load the sample on open so the page is immediately printable.
  (async () => {
    try { await render(await (await fetch(SAMPLE_URL)).text()); } catch { /* offline */ }
  })();
}
