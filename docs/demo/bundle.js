// Report bundles shared by the app (core/.../evidence/ReportBundle.kt), checked in the browser.

import { verifyAttestation, fromB64 } from "./attest.js";
import { EvidenceChain, fromQrPayload, isValid } from "./evidence.js";
import { checkWitnesses, independentKeys } from "./witness.js";

export const FORMAT = "thattu-report-1";

const toRecord = (r) => ({
  id: r.id,
  capturedAt: r.captured_at,
  room: r.room,
  location: r.location,
  kind: r.kind,
  measurement: r.measurement,
  method: r.method,
  calibration: r.calibration,
  measurementConfidence: r.measurement_confidence,
  defectConfidence: r.defect_confidence,
  mediaSha256: r.media_sha256,
  device: r.device,
  appVersion: r.app_version,
  previousHash: r.previous_hash,
});

/** Null for anything that is not a well-formed report bundle. */
export function decodeBundle(text) {
  try {
    const root = JSON.parse(text);
    if (root.format !== FORMAT) return null;
    const seal = fromQrPayload(root.seal);
    if (!seal || !Array.isArray(root.records)) return null;
    const witnessAttestation = Object.fromEntries(Object.entries(root.witness_attestation || {}).map(([fp, certs]) => [fp, certs.map(fromB64)]));
    return { records: root.records.map(toRecord), seal, attestation: (root.attestation || []).map(fromB64), witnessAttestation };
  } catch {
    return null;
  }
}

export const ANCHOR_UNIT = "clock_offset_s";
const TOLERANCE_MS = 2 * 60 * 1000;

/** Same rules as ClockCheck.inspect: times that step back, lie in the future, or anchors that show a wrong clock. */
export function clockIssues(records, now = Date.now()) {
  const issues = [];
  let latest = null;
  records.forEach((r, i) => {
    const t = Date.parse(r.capturedAt);
    if (latest !== null && t < latest - TOLERANCE_MS) issues.push({ index: i, kind: "STEPS_BACK", byMs: latest - t });
    if (t > now + TOLERANCE_MS) issues.push({ index: i, kind: "IN_THE_FUTURE", byMs: t - now });
    if (r.kind === "NOTE" && r.measurement?.unit === ANCHOR_UNIT && Math.abs(r.measurement.value * 1000) > TOLERANCE_MS) {
      issues.push({ index: i, kind: "WRONG_AT_ANCHOR", byMs: Math.abs(Math.round(r.measurement.value * 1000)) });
    }
    if (latest === null || t > latest) latest = t;
  });
  return issues;
}

/** The latest time anchor: { index, offsetS } (phone minus trusted time), or null. */
export function latestAnchor(records) {
  for (let i = records.length - 1; i >= 0; i--) {
    const r = records[i];
    if (r.kind === "NOTE" && r.measurement?.unit === ANCHOR_UNIT) return { index: i, offsetS: r.measurement.value };
  }
  return null;
}

/** Same checks as ReportBundle.check in the app. */
export async function checkBundle(bundle, now = Date.now()) {
  const chain = new EvidenceChain(bundle.records);
  const broken = await chain.firstBrokenLink();
  const sealValid = await isValid(bundle.seal);
  const headMatches = (await chain.head()) === bundle.seal.head;
  const attestation = bundle.attestation.length ? await verifyAttestation(bundle.attestation, bundle.seal.publicKey, now) : null;
  const clock = clockIssues(bundle.records, now);
  const witnesses = await checkWitnesses(bundle.records, bundle.seal.publicKey, bundle.witnessAttestation || {}, now);
  return {
    anchor: latestAnchor(bundle.records),
    records: bundle.records.length,
    firstBrokenLink: broken === -1 ? null : broken,
    sealValid,
    headMatches,
    attestation,
    clockIssues: clock,
    witnesses,
    independentKeys: independentKeys(witnesses),
    intact: broken === -1 && sealValid && headMatches,
  };
}
