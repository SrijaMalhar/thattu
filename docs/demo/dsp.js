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

const BAND_LO = 100;
const BAND_SPLIT = 1000;
const BAND_HI = 8000;
const SPECTRUM_MS = 50;
const ENVELOPE_HOP_MS = 1;
const DECAY_RATIO = 0.1;

function rms(x, from, to) {
  if (to <= from) return 0;
  let s = 0;
  for (let i = from; i < to; i++) s += x[i] * x[i];
  return Math.sqrt(s / (to - from));
}

/** Acoustic fingerprint of one tap, matching TapFeatures.kt. */
export function extractFeatures(window, rate, onset = 0) {
  if (onset < 0 || onset >= window.length) throw new Error("onset must fall inside the window");
  const tap = window.subarray ? window.subarray(onset) : window.slice(onset);

  let peak = 0;
  let clipped = false;
  for (let i = 0; i < tap.length; i++) {
    const a = Math.abs(tap[i]);
    if (a > peak) peak = a;
    if (a >= 0.999) clipped = true;
  }

  const specLen = Math.min(tap.length, Math.floor((rate * SPECTRUM_MS) / 1000));
  const spec = spectrum(tap.slice(0, specLen), rate);
  const total = bandPower(spec, BAND_LO, BAND_HI);
  const low = bandPower(spec, BAND_LO, BAND_SPLIT);

  const hop = Math.max(Math.floor((rate * ENVELOPE_HOP_MS) / 1000), 1);
  const frames = Math.floor(tap.length / hop);
  const env = new Float64Array(frames);
  for (let f = 0; f < frames; f++) env[f] = rms(tap, f * hop, f * hop + hop);

  let decayMs = 0;
  let level = 0;
  if (frames > 0) {
    let peakIdx = 0;
    for (let i = 0; i < frames; i++) if (env[i] > env[peakIdx]) peakIdx = i;
    level = env[peakIdx];
    const floor = level * DECAY_RATIO;
    decayMs = (frames - peakIdx) * ENVELOPE_HOP_MS;
    for (let i = peakIdx + 1; i < frames; i++) {
      if (env[i] < floor) { decayMs = (i - peakIdx) * ENVELOPE_HOP_MS; break; }
    }
  }
  const background = onset > 0 ? rms(window, 0, onset) : 0;
  const snrDb = background > 0 && level > 0 ? 20 * Math.log10(level / background) : 60;

  return {
    peak,
    centroidHz: centroidHz(spec, BAND_LO, BAND_HI),
    peakHz: peakHz(spec, BAND_LO, BAND_HI),
    lowBandRatio: total > 0 ? low / total : 0,
    decayMs,
    snrDb,
    clipped,
  };
}

function stat(xs, minStd) {
  const mean = xs.reduce((a, b) => a + b, 0) / xs.length;
  const variance = xs.reduce((a, x) => a + (x - mean) * (x - mean), 0) / xs.length;
  return { mean, std: Math.max(Math.sqrt(variance), minStd) };
}

/** Calibration from taps on a tile known to be solid, matching SolidReference in HollowScorer.kt. */
export function solidReference(taps) {
  if (taps.length < 3) throw new Error("need at least 3 reference taps");
  return {
    logDecay: stat(taps.map((t) => Math.log(Math.max(t.decayMs, 0.5))), 0.15),
    lowRatio: stat(taps.map((t) => t.lowBandRatio), 0.05),
    logCentroid: stat(taps.map((t) => Math.log(Math.max(t.centroidHz, 50))), 0.08),
  };
}

export function measurementConfidence(tap) {
  const snr = Math.min(Math.max((tap.snrDb - 10) / 20, 0), 1);
  const level = tap.peak < 0.02 ? 0.5 : 1;
  const clip = tap.clipped ? 0.6 : 1;
  return (0.2 + 0.8 * snr) * level * clip;
}

/** Hollow probability, measurement confidence and verdict for one tap. */
export function assessTap(ref, tap, { hollowAbove = 0.7, solidBelow = 0.3, minMeasurement = 0.4 } = {}) {
  const z = (s, x) => (x - s.mean) / s.std;
  const zDecay = z(ref.logDecay, Math.log(Math.max(tap.decayMs, 0.5)));
  const zLow = z(ref.lowRatio, tap.lowBandRatio);
  const zCentroid = z(ref.logCentroid, Math.log(Math.max(tap.centroidHz, 50)));
  const evidence = 0.9 * zDecay + 0.7 * zLow - 0.6 * zCentroid;
  const hollowProbability = 1 / (1 + Math.exp(-0.8 * (evidence - 3)));
  const measurement = measurementConfidence(tap);
  let verdict = "UNCERTAIN";
  if (measurement < minMeasurement) verdict = "RETAKE";
  else if (hollowProbability >= hollowAbove) verdict = "HOLLOW";
  else if (hollowProbability <= solidBelow) verdict = "SOLID";
  return { verdict, hollowProbability, measurementConfidence: measurement };
}

/** Small seeded PRNG so a demo board can be replayed. */
export function rng(seed = 1) {
  let s = seed >>> 0;
  return () => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function ring(amp, lengthMs, modes, tauMs, rate = SAMPLE_RATE) {
  const n = Math.floor((rate * lengthMs) / 1000);
  const out = new Float32Array(n);
  const weight = modes.reduce((a, [, w]) => a + w, 0);
  for (let i = 0; i < n; i++) {
    const t = i / rate;
    let v = 0;
    for (const [hz, w] of modes) v += w * Math.sin(2 * Math.PI * hz * t);
    out[i] = (amp * v) / weight * Math.exp(-t / (tauMs / 1000));
  }
  return out;
}

/** Fixed reference taps, identical to the Kotlin and Python test generators. */
export const synth = {
  solid: (amp = 0.5, lengthMs = 80) => ring(amp, lengthMs, [[2800, 1], [4600, 0.6]], 2.5),
  hollow: (amp = 0.5, lengthMs = 80) => ring(amp, lengthMs, [[650, 1], [1300, 0.5], [3000, 0.15]], 16),

  /** A randomised tap, so every press on the demo board sounds a little different. */
  varied(kind, rand, lengthMs = 120) {
    const u = (a, b) => a + (b - a) * rand();
    const amp = u(0.25, 0.6);
    if (kind === "solid") return ring(amp, lengthMs, [[u(2200, 3600), 1], [u(3800, 5600), u(0.3, 0.8)]], u(1.5, 4));
    return ring(amp, lengthMs, [[u(450, 900), 1], [u(1000, 1800), u(0.3, 0.7)], [u(2500, 3500), u(0.05, 0.3)]], u(9, 28));
  },

  /** Background noise, then the tap: returns the window and the tap's onset index. */
  withNoise(tap, rand, level = 0.002, preMs = 10, rate = SAMPLE_RATE) {
    const pre = Math.floor((rate * preMs) / 1000);
    const out = new Float32Array(pre + tap.length);
    for (let i = 0; i < out.length; i += 2) {
      const u1 = Math.max(rand(), 1e-12);
      const u2 = rand();
      const r = Math.sqrt(-2 * Math.log(u1));
      out[i] = level * r * Math.cos(2 * Math.PI * u2);
      if (i + 1 < out.length) out[i + 1] = level * r * Math.sin(2 * Math.PI * u2);
    }
    for (let i = 0; i < tap.length; i++) out[pre + i] += tap[i];
    return { window: out, onset: pre };
  },
};
