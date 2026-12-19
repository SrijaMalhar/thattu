// Crack width and ponding, the same algorithms as core/.../vision (CrackMeter, PondingTracker).
// Images are { width, height, pixels: Uint8ClampedArray } in row-major grey levels.

export function grayImage(width, height, pixels = new Uint8ClampedArray(width * height)) {
  if (width <= 0 || height <= 0) throw new Error("image must not be empty");
  if (pixels.length !== width * height) throw new Error("pixel count must be width × height");
  return { width, height, pixels };
}

/** Mean of each pixel's (2r+1)² neighbourhood, from a summed-area table. */
export function boxMean(img, radius) {
  const { width: w, height: h, pixels } = img;
  const w1 = w + 1;
  const sat = new Float64Array(w1 * (h + 1));
  for (let y = 0; y < h; y++) {
    let row = 0;
    for (let x = 0; x < w; x++) {
      row += pixels[y * w + x];
      sat[(y + 1) * w1 + x + 1] = sat[y * w1 + x + 1] + row;
    }
  }
  const out = new Float32Array(w * h);
  for (let y = 0; y < h; y++) {
    const y0 = Math.max(0, y - radius), y1 = Math.min(h, y + radius + 1);
    for (let x = 0; x < w; x++) {
      const x0 = Math.max(0, x - radius), x1 = Math.min(w, x + radius + 1);
      const sum = sat[y1 * w1 + x1] - sat[y0 * w1 + x1] - sat[y1 * w1 + x0] + sat[y0 * w1 + x0];
      out[y * w + x] = sum / ((x1 - x0) * (y1 - y0));
    }
  }
  return out;
}

export const count = (bits) => bits.reduce((n, b) => n + (b ? 1 : 0), 0);

/** 8-connected regions of a boolean mask, largest first. */
export function components(bits, w, h) {
  const seen = new Uint8Array(bits.length);
  const stack = new Int32Array(bits.length);
  const regions = [];
  for (let start = 0; start < bits.length; start++) {
    if (!bits[start] || seen[start]) continue;
    const region = new Uint8Array(bits.length);
    let top = 0, n = 0;
    stack[top++] = start;
    seen[start] = 1;
    while (top > 0) {
      const i = stack[--top];
      region[i] = 1;
      n++;
      const x = i % w, y = (i - x) / w;
      for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
        const nx = x + dx, ny = y + dy;
        if (nx < 0 || nx >= w || ny < 0 || ny >= h) continue;
        const j = ny * w + nx;
        if (bits[j] && !seen[j]) { seen[j] = 1; stack[top++] = j; }
      }
    }
    regions.push({ bits: region, count: n });
  }
  return regions.sort((a, b) => b.count - a.count);
}

// ---------- Cracks ----------

/** BRE Digest 251 damage categories by crack width; category 3 (moderate) and above needs an engineer. */
export const CRACK_CATEGORIES = [
  { name: "NEGLIGIBLE", upToMm: 0.1, label: "Hairline" },
  { name: "VERY_SLIGHT", upToMm: 1.0, label: "Fine" },
  { name: "SLIGHT", upToMm: 5.0, label: "Slight" },
  { name: "MODERATE", upToMm: 15.0, label: "Moderate" },
  { name: "SEVERE", upToMm: 25.0, label: "Severe" },
  { name: "VERY_SEVERE", upToMm: Number.MAX_VALUE, label: "Very severe" },
].map((c, i) => ({ ...c, needsEngineer: i >= 3 }));

export const crackCategory = (widthMm) => CRACK_CATEGORIES.find((c) => widthMm <= c.upToMm);

export const scaleFromLength = (pixels, millimetres) => {
  if (!(pixels > 0 && millimetres > 0)) throw new Error("reference must have a positive size");
  return millimetres / pixels;
};

/**
 * The largest region at least `contrast` grey levels darker than its neighbourhood, or null.
 * Several window sizes (r, 3r+2, 9r+8, …), as in the Kotlin core, so a crack wider than half
 * the small window stays whole instead of leaving only its edges.
 */
export function segmentCrack(img, { radius = 15, contrast = 25, minPixels = 40, scales = 3 } = {}) {
  const { width: w, height: h, pixels } = img;
  const means = [];
  for (let r = radius, k = 0; k < scales; k++, r = 3 * r + 2) means.push(boxMean(img, r));
  const dark = new Uint8Array(w * h);
  for (let i = 0; i < w * h; i++) dark[i] = means.some((m) => pixels[i] < m[i] - contrast) ? 1 : 0;
  const first = components(dark, w, h)[0];
  return first && first.count >= minPixels ? first.bits : null;
}

/** Distance from each crack pixel to the nearest background pixel (3-4 chamfer, pixel units). */
export function chamferDistance(bits, w, h) {
  const big = Math.floor(2147483647 / 4);
  const d = Int32Array.from(bits, (b) => (b ? big : 0));
  const at = (x, y) => (x >= 0 && x < w && y >= 0 && y < h ? d[y * w + x] : 0);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const i = y * w + x;
    if (d[i] === 0) continue;
    d[i] = Math.min(d[i], at(x - 1, y) + 3, at(x, y - 1) + 3, at(x - 1, y - 1) + 4, at(x + 1, y - 1) + 4);
  }
  for (let y = h - 1; y >= 0; y--) for (let x = w - 1; x >= 0; x--) {
    const i = y * w + x;
    if (d[i] === 0) continue;
    d[i] = Math.min(d[i], at(x + 1, y) + 3, at(x, y + 1) + 3, at(x + 1, y + 1) + 4, at(x - 1, y + 1) + 4);
  }
  return Float64Array.from(d, (v) => v / 3);
}

/** Zhang–Suen thinning down to a one-pixel centre line. */
export function thin(bits, w, h) {
  const m = Uint8Array.from(bits);
  const p = (x, y) => (x >= 0 && x < w && y >= 0 && y < h && m[y * w + x] ? 1 : 0);
  let changed = true;
  while (changed) {
    changed = false;
    for (let pass = 0; pass <= 1; pass++) {
      const remove = [];
      for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
        if (!m[y * w + x]) continue;
        const n = [p(x, y - 1), p(x + 1, y - 1), p(x + 1, y), p(x + 1, y + 1), p(x, y + 1), p(x - 1, y + 1), p(x - 1, y), p(x - 1, y - 1)];
        const b = n[0] + n[1] + n[2] + n[3] + n[4] + n[5] + n[6] + n[7];
        if (b < 2 || b > 6) continue;
        let a = 0;
        for (let k = 0; k < 8; k++) if (n[k] === 0 && n[(k + 1) % 8] === 1) a++;
        if (a !== 1) continue;
        const ok = pass === 0
          ? n[0] * n[2] * n[4] === 0 && n[2] * n[4] * n[6] === 0
          : n[0] * n[2] * n[6] === 0 && n[0] * n[4] * n[6] === 0;
        if (ok) remove.push(y * w + x);
      }
      if (remove.length) changed = true;
      for (const i of remove) m[i] = 0;
    }
  }
  return m;
}

/** Length of a one-pixel line: 1 per straight step, √2 per diagonal step, each link once. */
export function pathLength(skeleton, w, h) {
  const s = (x, y) => x >= 0 && x < w && y >= 0 && y < h && skeleton[y * w + x] === 1;
  let length = 0;
  for (let i = 0; i < skeleton.length; i++) {
    if (!skeleton[i]) continue;
    const x = i % w, y = (i - x) / w;
    if (s(x + 1, y)) length += 1;
    if (s(x, y + 1)) length += 1;
    if (s(x + 1, y + 1) && !s(x + 1, y) && !s(x, y + 1)) length += Math.SQRT2;
    if (s(x - 1, y + 1) && !s(x - 1, y) && !s(x, y + 1)) length += Math.SQRT2;
  }
  return length;
}

export function measureCrack(bits, w, h, mmPerPixel) {
  if (!(mmPerPixel > 0)) throw new Error("mmPerPixel must be positive");
  const distance = chamferDistance(bits, w, h);
  const skeleton = thin(bits, w, h);
  const skeletonLengthPx = pathLength(skeleton, w, h);
  let maxLocal = 0;
  for (let i = 0; i < skeleton.length; i++) if (skeleton[i]) maxLocal = Math.max(maxLocal, 2 * distance[i] - 1);
  const area = count(bits);
  // True length = centre line + one mean width, and area = mean × length: solve m² + L·m − A = 0.
  const meanPx = skeletonLengthPx > 0 || area > 0
    ? (-skeletonLengthPx + Math.sqrt(skeletonLengthPx * skeletonLengthPx + 4 * area)) / 2
    : 0;
  const maxPx = Math.max(maxLocal, meanPx);
  const lengthPx = skeletonLengthPx + meanPx;
  const maxWidthMm = maxPx * mmPerPixel;
  return {
    maxWidthMm,
    meanWidthMm: meanPx * mmPerPixel,
    lengthMm: lengthPx * mmPerPixel,
    category: crackCategory(maxWidthMm),
    measurementConfidence: Math.min(1, Math.max(0.1, (maxPx - 1) / 4)),
    crackPixels: area,
    skeleton,
  };
}

// ---------- Ponding ----------

/** Tracks poured water against a frame of the dry floor until it reaches the drain or stops spreading. */
export class PondingTracker {
  constructor(dry, drainX, drainY, { drainRadiusPx = 12, darkening = 18, minWetPixels = 60, settleFrames = 12, settleTolerance = 0.02, settleMovePx = 3 } = {}) {
    Object.assign(this, { dry, drainX, drainY, drainRadiusPx, darkening, minWetPixels, settleFrames, settleTolerance, settleMovePx });
    this.areas = [];
    this.centroids = [];
    this.firstCentroid = null;
    this.wetMask = null;
  }

  update(frame) {
    const { width: w, height: h } = frame;
    if (w !== this.dry.width || h !== this.dry.height) throw new Error("frames must match the dry reference");
    const dry = this.dry.pixels, px = frame.pixels, n0 = w * h;

    // A moving camera brightens or darkens everything; the median shift shows it.
    const shifts = new Int32Array(512);
    for (let i = 0; i < n0; i++) shifts[dry[i] - px[i] + 256]++;
    let median = 0;
    for (let i = 0, seen = 0; i < 512; i++) { seen += shifts[i]; if (seen * 2 >= n0) { median = i - 256; break; } }

    const wet = new Uint8Array(n0);
    for (let i = 0; i < n0; i++) wet[i] = dry[i] - px[i] - median >= this.darkening ? 1 : 0;
    const water = new Uint8Array(n0);
    for (const r of components(wet, w, h)) if (r.count >= this.minWetPixels) for (let i = 0; i < n0; i++) if (r.bits[i]) water[i] = 1;
    this.wetMask = water;

    let sx = 0, sy = 0, n = 0, gap = Number.MAX_VALUE;
    for (let i = 0; i < n0; i++) {
      if (!water[i]) continue;
      const x = i % w, y = (i - x) / w;
      sx += x; sy += y; n++;
      gap = Math.min(gap, Math.hypot(x - this.drainX, y - this.drainY));
    }
    this.areas.push(n);
    const centroid = n > 0 ? [sx / n, sy / n] : null;
    this.centroids.push(centroid);
    if (!this.firstCentroid && centroid) this.firstCentroid = centroid;
    let flowDeg = null;
    if (centroid && this.firstCentroid) {
      const dx = centroid[0] - this.firstCentroid[0], dy = centroid[1] - this.firstCentroid[1];
      if (Math.hypot(dx, dy) >= 2) flowDeg = ((Math.atan2(dx, -dy) * 180) / Math.PI + 360) % 360;
    }
    const reachesDrain = n > 0 && gap <= this.drainRadiusPx;
    const settled = this.#settled();
    const verdict = reachesDrain ? "REACHES_DRAIN" : settled && n > 0 ? "PONDS_AWAY" : "SPREADING";
    return {
      frames: this.areas.length,
      wetFraction: n / n0,
      centroidX: centroid?.[0] ?? null,
      centroidY: centroid?.[1] ?? null,
      reachesDrain,
      gapToDrainPx: n > 0 ? gap : null,
      flowDeg,
      settled,
      verdict,
      measurementConfidence: Math.min(1, Math.max(0.1, 1 - Math.abs(median) / 25)),
    };
  }

  #settled() {
    const a = this.areas;
    if (a.length < this.settleFrames || a[a.length - 1] < this.minWetPixels) return false;
    const recent = a.slice(-this.settleFrames);
    const hi = Math.max(...recent), lo = Math.min(...recent);
    if ((hi - lo) / hi > this.settleTolerance) return false;
    // A puddle that keeps its size while it runs across the floor is still flowing.
    const last = this.centroids.at(-1);
    return !!last && this.centroids.slice(-this.settleFrames).every((c) => c && Math.hypot(c[0] - last[0], c[1] - last[1]) <= this.settleMovePx);
  }
}

// ---------- Deterministic scenes, shared with the Kotlin parity test ----------

/** Light wall with a fixed texture and a dark crack drawn as a thick line. Same formula as VisionParityTest.kt. */
export function parityWall(w, h, x0, y0, x1, y1, width) {
  const img = grayImage(w, h);
  const len = Math.hypot(x1 - x0, y1 - y0);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    let v = 190 + ((x * 7 + y * 13) % 9) - 4 + Math.floor(x / 40);
    const t = Math.min(1, Math.max(0, ((x - x0) * (x1 - x0) + (y - y0) * (y1 - y0)) / (len * len)));
    if (Math.hypot(x - (x0 + t * (x1 - x0)), y - (y0 + t * (y1 - y0))) <= width / 2) v = 70;
    img.pixels[y * w + x] = v;
  }
  return img;
}

/** Tiled floor with grout lines, a fixed texture and optional water: wet floor reads 40 levels darker. */
export function parityFloor(w, h, frame = 0, water = null) {
  const img = grayImage(w, h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    let v = 175 + (x % 50 === 0 || y % 50 === 0 ? -30 : 0) + ((x * 5 + y * 3 + frame * 11) % 7) - 3;
    if (water && Math.hypot(x - water.cx, y - water.cy) <= water.r) v -= 40;
    img.pixels[y * w + x] = v;
  }
  return img;
}
