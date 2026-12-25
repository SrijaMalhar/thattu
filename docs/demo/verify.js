import { checkBundle, decodeBundle } from "./bundle.js";

const $ = (id) => document.getElementById(id);
let current = null;

function status(text, bad = false) {
  $("status").hidden = false;
  $("status").textContent = text;
  $("status").className = `status${bad ? " bad" : ""}`;
}

function row(ok, title, detail) {
  const li = document.createElement("li");
  li.className = ok === null ? "neutral" : ok ? "ok" : "bad";
  li.innerHTML = `<span class="mark">${ok === null ? "–" : ok ? "✓" : "✗"}</span> <b></b> <span class="muted"></span>`;
  li.querySelector("b").textContent = title;
  li.querySelector(".muted").textContent = detail;
  return li;
}

const BOOT = {
  VERIFIED: "booted its maker's signed software",
  SELF_SIGNED: "runs modified system software",
  UNVERIFIED: "runs unverified system software",
  FAILED: "failed its boot check",
  UNKNOWN: "did not report how it booted",
};

async function show(text) {
  const bundle = decodeBundle(text);
  if (!bundle) {
    status("This is not a Thattu report file (thattu-report-1).", true);
    $("results").hidden = $("records-card").hidden = true;
    return;
  }
  current = text;
  $("tamper").disabled = false;
  const c = await checkBundle(bundle);
  const checks = $("checks");
  checks.innerHTML = "";
  checks.append(row(c.firstBrokenLink === null, "Chain", c.firstBrokenLink === null
    ? `all ${c.records} links hold`
    : `record ${c.firstBrokenLink + 1} does not follow the record before it: something was edited, removed or reordered`));
  checks.append(row(c.sealValid && c.headMatches, "Seal", !c.sealValid
    ? "the signature does not verify"
    : c.headMatches ? `signature valid over head ${bundle.seal.head.slice(0, 16)}…` : "the records no longer hash to the head that was signed"));
  const a = c.attestation;
  checks.append(row(a ? a.trustworthy : null, "Hardware key", !a
    ? "the report carries no attestation certificates"
    : a.trustworthy
      ? `attested by Google, key in ${a.keyLevel === "STRONGBOX" ? "StrongBox" : "the TEE"}; the phone ${BOOT[a.verifiedBoot]}${a.bootloaderLocked ? " with a locked bootloader" : ""}`
      : a.problems.join("; ") || `key level ${a.keyLevel}`));
  const w = c.witnesses || [];
  checks.append(row(w.length ? w.every((x) => x.valid) && c.independentKeys > 1 : null, "Witnesses", !w.length
    ? "nobody else co-signed this report"
    : `${c.independentKeys} independent keys: the phone that sealed it, plus ${w.filter((x) => x.valid && !x.sameAsSealKey).map((x) => x.role).join(", ") || "no valid witness"}` +
      (w.some((x) => !x.valid) ? `; ${w.filter((x) => !x.valid).length} witness signature does not verify` : "") +
      (w.some((x) => x.attestation?.trustworthy) ? "; witness key attested by Google" : "")));
  const span = (ms) => (ms >= 2 * 86400000 ? `${Math.round(ms / 86400000)} days` : ms >= 3600000 ? `${Math.round(ms / 3600000)} h` : `${Math.round(ms / 60000)} min`);
  const ISSUE = {
    STEPS_BACK: (i) => `record ${i.index + 1} is ${span(i.byMs)} earlier than a record before it`,
    IN_THE_FUTURE: (i) => `record ${i.index + 1} is ${span(i.byMs)} in the future`,
    WRONG_AT_ANCHOR: (i) => `record ${i.index + 1} shows the phone's clock was ${span(i.byMs)} off trusted time`,
  };
  const anchor = c.anchor
    ? ` Checked against network or satellite time at record ${c.anchor.index + 1}: ${Math.abs(c.anchor.offsetS).toFixed(1)} s ${c.anchor.offsetS >= 0 ? "ahead" : "behind"}.`
    : " No trusted-time check in this report, so a clock that was wrong from the start would not show.";
  checks.append(row(c.clockIssues.length === 0, "Clock", (c.clockIssues.length === 0
    ? "times run forward in capture order."
    : c.clockIssues.map((i) => ISSUE[i.kind](i)).join("; ") + ".") + anchor));
  $("results").hidden = false;
  $("summary").textContent = c.intact
    ? "The records are exactly what the phone sealed."
    : "This report was changed after it was sealed. Do not rely on it.";
  status(c.intact ? "Report intact." : "Report has been tampered with.", !c.intact);

  const list = $("records");
  list.innerHTML = "";
  bundle.records.forEach((r, i) => {
    const li = document.createElement("li");
    if (c.firstBrokenLink !== null && i >= c.firstBrokenLink) li.className = "broken";
    const m = r.measurement ? `${r.measurement.value} ${r.measurement.unit}` : "";
    li.textContent = `${r.capturedAt.replace("T", " ").replace("Z", " UTC")} · ${r.kind} · ${r.room} · ${r.location} ${m ? "· " + m : ""}`;
    list.append(li);
  });
  $("records-card").hidden = false;
}

$("file").addEventListener("change", async (e) => {
  const f = e.target.files[0];
  if (f) await show(await f.text());
});

$("sample").addEventListener("click", async () => {
  await show(await (await fetch("demo/test/fixtures/report.thattu.json")).text());
});

$("sample-witness").addEventListener("click", async () => {
  await show(await (await fetch("demo/test/fixtures/witnessed.thattu.json")).text());
});

$("tamper").addEventListener("click", async () => {
  const root = JSON.parse(current);
  const r = root.records.find((x) => x.measurement) || root.records[0];
  if (r.measurement) r.measurement.value = Number((r.measurement.value * 0.25).toFixed(3));
  else r.room = r.room + " (edited)";
  await show(JSON.stringify(root));
});
