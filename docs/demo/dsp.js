// Tap acoustics for the web demo. A line-for-line port of core/.../acoustic in the Kotlin app,
// so the browser and the phone score the same tap the same way.

export const SAMPLE_RATE = 48000;

export function isPowerOfTwo(n) {
  return n > 0 && (n & (n - 1)) === 0;
}

export function nextPowerOfTwo(n) {
  let p = 1;
  while (p < n) p <<= 1;
  return p;
}

/** In-place iterative radix-2 FFT. */
export function fft(re, im) {
  const n = re.length;
  if (n !== im.length || !isPowerOfTwo(n)) throw new Error("fft needs equal power-of-two arrays");
  for (let i = 1, j = 0; i < n; i++) {
    let bit = n >> 1;
    for (; j & bit; bit >>= 1) j ^= bit;
    j ^= bit;
    if (i < j) {
      [re[i], re[j]] = [re[j], re[i]];
      [im[i], im[j]] = [im[j], im[i]];
    }
  }
  for (let len = 2; len <= n; len <<= 1) {
    const half = len / 2;
    const angle = (-2 * Math.PI) / len;
    const stepRe = Math.cos(angle);
    const stepIm = Math.sin(angle);
    for (let start = 0; start < n; start += len) {
      let wRe = 1;
      let wIm = 0;
      for (let k = 0; k < half; k++) {
        const a = start + k;
        const b = a + half;
        const tRe = re[b] * wRe - im[b] * wIm;
        const tIm = re[b] * wIm + im[b] * wRe;
        re[b] = re[a] - tRe;
        im[b] = im[a] - tIm;
        re[a] += tRe;
        im[a] += tIm;
        const nextRe = wRe * stepRe - wIm * stepIm;
        wIm = wRe * stepIm + wIm * stepRe;
        wRe = nextRe;
      }
    }
  }
}

/** Hann-windowed, zero-padded one-sided power spectrum. */
export function spectrum(samples, rate) {
  const n = samples.length;
  const size = nextPowerOfTwo(n);
  const re = new Float64Array(size);
  const im = new Float64Array(size);
  for (let i = 0; i < n; i++) {
    const w = n === 1 ? 1 : 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / (n - 1));
    re[i] = samples[i] * w;
  }
  fft(re, im);
  const half = size / 2 + 1;
  const power = new Float64Array(half);
  for (let i = 0; i < half; i++) power[i] = re[i] * re[i] + im[i] * im[i];
  return { power, binHz: rate / size };
}

function binRange(spec, loHz, hiHz) {
  const last = spec.power.length - 1;
  const lo = Math.max(Math.ceil(loHz / spec.binHz), 0);
  const hi = Math.min(Math.floor(Math.min(hiHz, last * spec.binHz) / spec.binHz), last);
  return [lo, hi];
}

export function bandPower(spec, loHz, hiHz) {
  const [lo, hi] = binRange(spec, loHz, hiHz);
  let sum = 0;
  for (let b = lo; b <= hi; b++) sum += spec.power[b];
  return sum;
}

export function centroidHz(spec, loHz, hiHz) {
  const [lo, hi] = binRange(spec, loHz, hiHz);
  let weighted = 0;
  let total = 0;
  for (let b = lo; b <= hi; b++) {
    weighted += spec.power[b] * b * spec.binHz;
    total += spec.power[b];
  }
  return total > 0 ? weighted / total : 0;
}

export function peakHz(spec, loHz, hiHz) {
  const [lo, hi] = binRange(spec, loHz, hiHz);
  let best = -1;
  for (let b = lo; b <= hi; b++) if (best < 0 || spec.power[b] > spec.power[best]) best = b;
  return best < 0 ? 0 : best * spec.binHz;
}

/** Streaming tap-onset detector, matching TapDetector.kt. */
export class TapDetector {
  constructor(rate, { hopMs = 2, thresholdDb = 18, minRms = 0.005, refractoryMs = 150 } = {}) {
    this.hop = Math.max(Math.floor((rate * hopMs) / 1000), 1);
    this.refractory = Math.floor((rate * refractoryMs) / 1000);
    this.ratio = Math.pow(10, thresholdDb / 20);
    this.minRms = minRms;
    this.frame = new Float32Array(this.hop);
    this.reset();
  }

  reset() {
    this.filled = 0;
    this.frameStart = 0;
    this.noise = -1;
    this.lastOnset = -1e15;
  }

  /** Feeds a chunk; returns absolute sample indices where taps start. */
  process(chunk) {
    const onsets = [];
    for (let i = 0; i < chunk.length; i++) {
      this.frame[this.filled++] = chunk[i];
      if (this.filled === this.hop) {
        const onset = this.analyse();
        if (onset !== null) onsets.push(onset);
        this.frameStart += this.hop;
        this.filled = 0;
      }
    }
    return onsets;
  }

  detect(samples) {
    this.reset();
    return this.process(samples);
  }

  analyse() {
    let sum = 0;
    for (let i = 0; i < this.hop; i++) sum += this.frame[i] * this.frame[i];
    const rms = Math.sqrt(sum / this.hop);
    if (this.noise < 0) {
      this.noise = Math.max(rms, 1e-6);
      return null;
    }
    const threshold = Math.max(this.minRms, this.noise * this.ratio);
    if (rms > threshold) {
      if (this.frameStart - this.lastOnset < this.refractory) return null;
      let first = 0;
      for (let i = 0; i < this.hop; i++) {
        if (Math.abs(this.frame[i]) >= threshold) { first = i; break; }
      }
      this.lastOnset = this.frameStart + first;
      return this.lastOnset;
    }
    if (this.frameStart - this.lastOnset > this.refractory) {
      this.noise = rms < this.noise ? 0.5 * this.noise + 0.5 * rms : 0.97 * this.noise + 0.03 * rms;
      this.noise = Math.max(this.noise, 1e-6);
    }
    return null;
  }
}
