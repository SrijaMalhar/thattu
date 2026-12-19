// Report bundles shared by the app (core/.../evidence/ReportBundle.kt), checked in the browser.

import { verifyAttestation, fromB64 } from "./attest.js";
import { EvidenceChain, fromQrPayload, isValid } from "./evidence.js";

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
    return { records: root.records.map(toRecord), seal, attestation: (root.attestation || []).map(fromB64) };
  } catch {
    return null;
  }
}

/** Same checks as ReportBundle.check in the app. */
export async function checkBundle(bundle, now = Date.now()) {
  const chain = new EvidenceChain(bundle.records);
  const broken = await chain.firstBrokenLink();
  const sealValid = await isValid(bundle.seal);
  const headMatches = (await chain.head()) === bundle.seal.head;
  const attestation = bundle.attestation.length ? await verifyAttestation(bundle.attestation, bundle.seal.publicKey, now) : null;
  // A time earlier than a record before it means the clock was wound back; later than now, set ahead.
  const tolerance = 2 * 60 * 1000;
  const clockIssues = [];
  let latest = null;
  bundle.records.forEach((r, i) => {
    const t = Date.parse(r.capturedAt);
    if (latest !== null && t < latest - tolerance) clockIssues.push({ index: i, kind: "STEPS_BACK" });
    if (t > now + tolerance) clockIssues.push({ index: i, kind: "IN_THE_FUTURE" });
    if (latest === null || t > latest) latest = t;
  });
  return {
    records: bundle.records.length,
    firstBrokenLink: broken === -1 ? null : broken,
    sealValid,
    headMatches,
    attestation,
    clockIssues,
    intact: broken === -1 && sealValid && headMatches,
  };
}
