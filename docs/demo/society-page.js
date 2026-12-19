import { checkBundle, decodeBundle } from "./bundle.js";
import { EvidenceChain, newSigningKey, seal } from "./evidence.js";
import { societySummary } from "./society.js";

const $ = (id) => document.getElementById(id);

const KIND = { TAP: "Hollow tiles", DRAIN: "Floors that don't drain", CRACK: "Cracks", PONDING: "Water pooling", DAMP: "Damp" };

function describe(d) {
  const v = d.measurement?.value;
  switch (d.kind) {
    case "TAP": return `hollow tile ${d.location} (${Math.round(v * 100)}%)`;
    case "DRAIN": return `${d.location}: ${v < 0 ? `falls ${Math.abs(v).toFixed(1)} mm/m away from the drain` : `only ${v.toFixed(1)} mm/m toward the drain`}`;
    case "CRACK": return `crack, ${d.location} (${v.toFixed(1)} mm)`;
    default: return `${d.kind.toLowerCase()}, ${d.location}`;
  }
}

async function load(files) {
  const reports = {}, intact = {}, problems = [];
  for (const { name, text } of files) {
    const flat = name.replace(/\.thattu\.json$|\.json$/i, "");
    const b = decodeBundle(text);
    if (!b) { problems.push(`${name} is not a Thattu report`); continue; }
    const c = await checkBundle(b);
    reports[flat] = b.records;
    intact[flat] = c.intact;
  }
  render(societySummary(reports, intact), problems);
}

function render(s, problems) {
  const bad = s.flats.filter((f) => !f.intact).length;
  $("status").hidden = false;
  $("status").className = `status${bad || problems.length ? " bad" : ""}`;
  $("status").textContent = [`${s.flats.length} flat report(s) loaded.`, bad ? `${bad} failed the chain or seal check.` : "", ...problems].filter(Boolean).join(" ");

  $("stats").innerHTML = "";
  for (const [label, value] of [["Flats", s.flats.length], ["Open defects", s.totalDefects], ["Need an engineer", s.flats.filter((f) => f.needsEngineer).length]]) {
    const d = document.createElement("div");
    d.className = "stat";
    d.innerHTML = "<b></b><span></span>";
    d.querySelector("b").textContent = value;
    d.querySelector("span").textContent = label;
    $("stats").append(d);
  }

  const pl = $("patterns");
  pl.innerHTML = "";
  if (!s.patterns.length) {
    const li = document.createElement("li");
    li.className = "neutral";
    li.textContent = "No defect shows up in most flats yet (needs at least 3 flats and half of those tested).";
    pl.append(li);
  }
  for (const p of s.patterns) {
    const li = document.createElement("li");
    li.className = "bad";
    li.textContent = `${KIND[p.kind] || p.kind}: ${p.flatsWithDefect} of ${p.flatsTested} flats (${Math.round(p.share * 100)}%). Likely the building's workmanship, not one flat's bad luck.`;
    pl.append(li);
  }

  const tb = $("flats");
  tb.innerHTML = "";
  for (const f of s.flats) {
    const tr = document.createElement("tr");
    if (!f.intact) tr.className = "broken";
    for (const cell of [f.flat, f.intact ? "✓ intact" : "✗ tampered, not counted", f.spotsTested, f.defects.map(describe).join("; ") || "none", f.needsEngineer ? "Yes" : ""]) {
      const td = document.createElement("td");
      td.textContent = cell;
      tr.append(td);
    }
    tb.append(tr);
  }

  const trusted = s.flats.filter((f) => f.intact && f.defects.length);
  const lines = [
    "To: [Promoter / builder name]",
    "Project: [Project name], RERA registration [number]",
    `Date: ${new Date().toISOString().slice(0, 10)}`,
    "",
    "Subject: Defects found across the building, notice under Section 14(3) of the",
    "Real Estate (Regulation and Development) Act, 2016",
    "",
    `The residents' association inspected ${s.flats.length} flats with Thattu. Each finding is a signed,`,
    "hash-chained record; the report files are attached and can be checked at",
    "srijamalhar.github.io/thattu/verify.html.",
    "",
  ];
  if (s.patterns.length) {
    lines.push("Defects common to the building:");
    s.patterns.forEach((p, i) => lines.push(`${i + 1}. ${KIND[p.kind] || p.kind} in ${p.flatsWithDefect} of ${p.flatsTested} flats inspected.`));
    lines.push("");
  }
  lines.push("Defects by flat:");
  trusted.forEach((f) => lines.push(`- ${f.flat}: ${f.defects.map(describe).join("; ")}`));
  if (!trusted.length) lines.push("- [none recorded]");
  lines.push("", "We request that these be rectified free of charge within 30 days of this notice.", "", "[Secretary, residents' association]");
  $("letter").value = lines.join("\n");

  for (const id of ["overview", "flats-card", "letter-card"]) $(id).hidden = false;
}

$("files").addEventListener("change", async (e) => {
  await load(await Promise.all([...e.target.files].map(async (f) => ({ name: f.name, text: await f.text() }))));
});

/** Five flats sealed right here, one of them edited afterwards, so every part of the page shows. */
$("sample").addEventListener("click", async () => {
  const flats = {
    "A-101": [["DRAIN", 4, "Shower floor"], ["TAP", 0.9, "Tile B2"]],
    "A-102": [["DRAIN", 6, "Shower floor"], ["TAP", 0.1, "Tile B2"]],
    "A-201": [["DRAIN", -2, "Shower floor"], ["CRACK", 6.5, "Hall wall"]],
    "A-202": [["DRAIN", 14, "Shower floor"], ["TAP", 0.95, "Tile A1"]],
    "A-301": [["DRAIN", 3.5, "Shower floor"], ["TAP", 0.8, "Tile C3"]],
  };
  const unit = { TAP: "p_hollow", DRAIN: "mm/m", CRACK: "mm" };
  const files = [];
  for (const [flat, rows] of Object.entries(flats)) {
    const chain = new EvidenceChain();
    let i = 0;
    for (const [kind, value, location] of rows) {
      await chain.append({
        id: `${flat}-${++i}`, capturedAt: `2026-12-15T10:0${i}:00Z`, room: "Bathroom", location, kind,
        measurement: { value, unit: unit[kind] }, method: "sample", calibration: null, measurementConfidence: 0.9,
        defectConfidence: 0.5, mediaSha256: [], device: "sample", appVersion: "web-demo",
      });
    }
    const s = await seal(chain, await newSigningKey());
    const b64 = (u) => btoa(String.fromCharCode(...u)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
    const toJson = (r) => ({
      app_version: r.appVersion, calibration: r.calibration, captured_at: r.capturedAt, defect_confidence: r.defectConfidence,
      device: r.device, id: r.id, kind: r.kind, location: r.location, measurement: r.measurement,
      measurement_confidence: r.measurementConfidence, media_sha256: r.mediaSha256, method: r.method, previous_hash: r.previousHash, room: r.room,
    });
    const records = chain.records.map(toJson);
    if (flat === "A-102") records[0].measurement.value = 15; // someone "fixed" the drain reading after sealing
    files.push({ name: `${flat}.thattu.json`, text: JSON.stringify({ format: "thattu-report-1", seal: ["thattu1", s.head, b64(s.signature), b64(s.publicKey)].join(":"), records, attestation: [] }) });
  }
  await load(files);
});
