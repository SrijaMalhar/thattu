"""Tap onset detection, matching core/.../acoustic/TapDetector.kt."""

from __future__ import annotations

import numpy as np


def detect(samples: np.ndarray, rate: int, hop_ms: float = 2.0, threshold_db: float = 18.0,
           min_rms: float = 0.005, refractory_ms: float = 150.0) -> list[int]:
    hop = max(int(rate * hop_ms / 1000), 1)
    refractory = int(rate * refractory_ms / 1000)
    ratio = 10 ** (threshold_db / 20)
    noise = -1.0
    last = -(10 ** 12)
    onsets: list[int] = []
    samples = np.asarray(samples, dtype=np.float64)

    for start in range(0, len(samples) - hop + 1, hop):
        frame = samples[start:start + hop]
        rms = float(np.sqrt(np.mean(frame * frame)))
        if noise < 0:
            noise = max(rms, 1e-6)
            continue
        threshold = max(min_rms, noise * ratio)
        if rms > threshold:
            if start - last < refractory:
                continue
            above = np.nonzero(np.abs(frame) >= threshold)[0]
            onset = start + (int(above[0]) if len(above) else 0)
            onsets.append(onset)
            last = onset
            continue
        if start - last > refractory:
            noise = 0.5 * noise + 0.5 * rms if rms < noise else 0.97 * noise + 0.03 * rms
            noise = max(noise, 1e-6)
    return onsets
