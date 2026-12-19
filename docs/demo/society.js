// Housing-society view over many flats' reports: the same rules as core/.../society/SocietySummary.kt.

import { crackCategory } from "./vision.js";

export const PATTERN_MIN_FLATS = 3;
export const PATTERN_MIN_SHARE = 0.5;

/** Same thresholds as HealthTimeline.isDefect. */
export function isDefect(r) {
  const v = r.measurement?.value;
  if (v === undefined || v === null) return false;
  switch (r.kind) {
    case "TAP": return v >= 0.7;
    case "DRAIN": return v < 10;
    case "CRACK": return v >= 0.1;
    default: return r.defectConfidence >= 0.7;
  }
}

/** The latest reading of each spot (room, location, test), so a verified repair replaces the defect. */
export function latestBySpot(records) {
  const latest = new Map();
  for (const r of records) {
    const key = `${r.room}\u0000${r.location}\u0000${r.kind}`;
    const seen = latest.get(key);
    if (!seen || Date.parse(r.capturedAt) > Date.parse(seen.capturedAt)) latest.set(key, r);
  }
  return [...latest.values()];
}

/** reports: { flat: records[] }, intact: { flat: boolean }. */
export function societySummary(reports, intact = {}) {
  const flats = Object.entries(reports).map(([flat, records]) => {
    const latest = latestBySpot(records);
    const defects = latest.filter(isDefect);
    return {
      flat,
      spotsTested: latest.length,
      defects,
      needsEngineer: defects.some((d) => d.kind === "CRACK" && crackCategory(d.measurement.value).needsEngineer),
      intact: intact[flat] ?? true,
    };
  }).sort((a, b) => (b.needsEngineer - a.needsEngineer) || (b.defects.length - a.defects.length) || (a.flat < b.flat ? -1 : a.flat > b.flat ? 1 : 0));

  // Patterns are built from intact reports only; a tampered report's numbers can't be counted on.
  const trusted = Object.entries(reports).filter(([flat]) => intact[flat] ?? true).map(([, rs]) => rs);
  const kinds = new Set(trusted.flat().map((r) => r.kind));
  const patterns = [...kinds].map((kind) => {
    const flatsTested = trusted.filter((rs) => rs.some((r) => r.kind === kind)).length;
    const flatsWithDefect = flats.filter((f) => f.intact && f.defects.some((d) => d.kind === kind)).length;
    return { kind, flatsWithDefect, flatsTested, share: flatsWithDefect / flatsTested };
  }).filter((p) => p.flatsWithDefect >= PATTERN_MIN_FLATS && p.share >= PATTERN_MIN_SHARE).sort((a, b) => b.share - a.share);

  return { flats, patterns, totalDefects: flats.filter((f) => f.intact).reduce((n, f) => n + f.defects.length, 0) };
}
