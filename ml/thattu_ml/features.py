"""Tap features, kept identical to core/.../acoustic/TapFeatures.kt so training matches the phone."""

from __future__ import annotations

from dataclasses import dataclass, asdict

import numpy as np

BAND_LO = 100.0
BAND_SPLIT = 1000.0
BAND_HI = 8000.0
SPECTRUM_MS = 50
ENVELOPE_HOP_MS = 1.0
DECAY_RATIO = 0.1  # -20 dB in amplitude

FEATURE_NAMES = ("centroid_hz", "peak_hz", "low_band_ratio", "decay_ms")


@dataclass(frozen=True)
class TapFeatures:
    peak: float
    centroid_hz: float
    peak_hz: float
    low_band_ratio: float
    decay_ms: float
    snr_db: float
    clipped: bool

    def vector(self) -> np.ndarray:
        """Model inputs: log scales for the quantities that vary over orders of magnitude."""
        return np.array([
            np.log(max(self.centroid_hz, 50.0)),
            np.log(max(self.peak_hz, 50.0)),
            self.low_band_ratio,
            np.log(max(self.decay_ms, 0.5)),
        ])

    def as_dict(self) -> dict:
        return asdict(self)


def _next_pow2(n: int) -> int:
    p = 1
    while p < n:
        p <<= 1
    return p


def power_spectrum(samples: np.ndarray, rate: int) -> tuple[np.ndarray, float]:
    """Hann-windowed, zero-padded one-sided power spectrum and its bin width in Hz."""
    n = len(samples)
    nfft = _next_pow2(n)
    window = np.hanning(n) if n > 1 else np.ones(1)
    spec = np.fft.rfft(samples.astype(np.float64) * window, nfft)
    return np.abs(spec) ** 2, rate / nfft


def _band(power: np.ndarray, bin_hz: float, lo: float, hi: float) -> slice:
    start = max(int(np.ceil(lo / bin_hz)), 0)
    stop = min(int(np.floor(min(hi, (len(power) - 1) * bin_hz) / bin_hz)), len(power) - 1)
    return slice(start, stop + 1)


def _rms(x: np.ndarray) -> float:
    return float(np.sqrt(np.mean(np.square(x, dtype=np.float64)))) if len(x) else 0.0


def envelope(tap: np.ndarray, rate: int) -> np.ndarray:
    hop = max(int(rate * ENVELOPE_HOP_MS / 1000), 1)
    frames = len(tap) // hop
    return np.array([_rms(tap[i * hop:(i + 1) * hop]) for i in range(frames)])


def decay_ms(env: np.ndarray) -> float:
    if len(env) == 0:
        return 0.0
    peak_idx = int(np.argmax(env))
    floor = env[peak_idx] * DECAY_RATIO
    after = np.nonzero(env[peak_idx + 1:] < floor)[0]
    if len(after):
        return float((after[0] + 1) * ENVELOPE_HOP_MS)
    return float((len(env) - peak_idx) * ENVELOPE_HOP_MS)


def extract(window: np.ndarray, rate: int, onset: int = 0) -> TapFeatures:
    """Features for one tap. Samples before `onset` are treated as background noise."""
    if not 0 <= onset < len(window):
        raise ValueError("onset must fall inside the window")
    window = np.asarray(window, dtype=np.float64)
    tap = window[onset:]

    peak = float(np.max(np.abs(tap)))
    clipped = bool(np.any(np.abs(tap) >= 0.999))

    spec_len = min(len(tap), rate * SPECTRUM_MS // 1000)
    power, bin_hz = power_spectrum(tap[:spec_len], rate)
    band = _band(power, bin_hz, BAND_LO, BAND_HI)
    low = _band(power, bin_hz, BAND_LO, BAND_SPLIT)
    freqs = np.arange(len(power)) * bin_hz
    total = float(np.sum(power[band]))

    env = envelope(tap, rate)
    level = float(np.max(env)) if len(env) else 0.0
    background = _rms(window[:onset]) if onset > 0 else 0.0
    snr = 20 * np.log10(level / background) if background > 0 and level > 0 else 60.0

    return TapFeatures(
        peak=peak,
        centroid_hz=float(np.sum(power[band] * freqs[band]) / total) if total > 0 else 0.0,
        peak_hz=float(freqs[band][np.argmax(power[band])]) if total > 0 else 0.0,
        low_band_ratio=float(np.sum(power[low]) / total) if total > 0 else 0.0,
        decay_ms=decay_ms(env),
        snr_db=float(snr),
        clipped=clipped,
    )
