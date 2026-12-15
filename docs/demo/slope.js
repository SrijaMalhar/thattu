// Floor slope from the gravity vector, matching core/.../slope in the Kotlin app.
// Directions are in the phone's frame: 0° = top edge, 90° = right edge.

const G = 9.80665;

const mean = (samples) => {
  const n = samples.length;
  if (!n) throw new Error("need at least one sample");
  const s = samples.reduce((a, v) => ({ x: a.x + v.x, y: a.y + v.y, z: a.z + v.z }), { x: 0, y: 0, z: 0 });
  return { x: s.x / n, y: s.y / n, z: s.z / n };
};

function stability(samples) {
  if (samples.length < 2) return 0.5;
  const m = mean(samples);
  const spread = Math.sqrt(samples.reduce((a, v) => a + (v.x - m.x) ** 2 + (v.y - m.y) ** 2, 0) / samples.length);
  const spreadDeg = ((spread / G) * 180) / Math.PI;
  const moving = Math.abs(Math.hypot(m.x, m.y, m.z) - G) > 0.3;
  const steady = Math.min(Math.max(1 - spreadDeg / 0.5, 0), 1);
  return moving ? steady * 0.3 : steady;
}

function reading(r, stab) {
  const inPlane = Math.hypot(r.x, r.y);
  const tiltDeg = (Math.atan2(inPlane, r.z) * 180) / Math.PI;
  const fallMmPerM = r.z > 0 ? (inPlane / r.z) * 1000 : Infinity;
  const downhillDeg = inPlane === 0 ? 0 : ((Math.atan2(-r.x, -r.y) * 180) / Math.PI + 360) % 360;
  return { tiltDeg, fallMmPerM, downhillDeg, stability: stab };
}

export function fromGravity(samples) {
  return reading(mean(samples), stability(samples));
}

/** Two readings at one spot, the second with the phone turned 180°: the sensor's own offset cancels. */
export function fromReversal(first, turned) {
  const a = mean(first);
  const b = mean(turned);
  return reading({ x: (a.x - b.x) / 2, y: (a.y - b.y) / 2, z: (a.z + b.z) / 2 }, Math.min(stability(first), stability(turned)));
}

/** Fall in mm per metre toward a bearing; positive means that way is downhill. */
export function fallToward(r, bearingDeg) {
  return r.fallMmPerM * Math.cos(((r.downhillDeg - bearingDeg) * Math.PI) / 180);
}

export const DEFAULT_MINIMUM_MM_PER_M = 10;

export function drainCheck(r, bearingDeg = 0, minimum = DEFAULT_MINIMUM_MM_PER_M) {
  const fall = fallToward(r, bearingDeg);
  const verdict = fall < 0 ? "FALLS_AWAY" : fall < minimum ? "TOO_FLAT" : "DRAINS";
  return { fallTowardDrainMmPerM: fall, minimumMmPerM: minimum, verdict };
}

/** Gravity reading for a floor falling `deg` toward `bearingDeg`, used by the desktop simulator. */
export function simulatedGravity(deg, bearingDeg, bias = { x: 0, y: 0 }) {
  const t = (deg * Math.PI) / 180;
  const b = (bearingDeg * Math.PI) / 180;
  return { x: -G * Math.sin(t) * Math.sin(b) + bias.x, y: -G * Math.sin(t) * Math.cos(b) + bias.y, z: G * Math.cos(t) };
}
