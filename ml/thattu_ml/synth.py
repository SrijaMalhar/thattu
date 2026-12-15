"""Synthetic taps for tests and pipeline checks. Real training uses recorded taps (see docs/data-collection.md)."""

from __future__ import annotations

import numpy as np

from . import SAMPLE_RATE


def ring(amp: float, length_ms: int, modes: list[tuple[float, float]], tau_ms: float,
         rate: int = SAMPLE_RATE) -> np.ndarray:
    t = np.arange(rate * length_ms // 1000) / rate
    weight = sum(w for _, w in modes)
    wave = sum(w * np.sin(2 * np.pi * hz * t) for hz, w in modes) / weight
    return (amp * wave * np.exp(-t / (tau_ms / 1000))).astype(np.float32)


def solid(amp: float = 0.5, length_ms: int = 80) -> np.ndarray:
    """Short, bright click of a bonded tile."""
    return ring(amp, length_ms, [(2800.0, 1.0), (4600.0, 0.6)], tau_ms=2.5)


def hollow(amp: float = 0.5, length_ms: int = 80) -> np.ndarray:
    """Lower, longer drum-like ring of a tile over a void."""
    return ring(amp, length_ms, [(650.0, 1.0), (1300.0, 0.5), (3000.0, 0.15)], tau_ms=16.0)


def varied(label: str, rng: np.random.Generator, length_ms: int = 80) -> np.ndarray:
    """A randomised tap so a classifier cannot memorise one waveform."""
    amp = rng.uniform(0.1, 0.7)
    if label == "solid":
        base = [(rng.uniform(2200, 3600), 1.0), (rng.uniform(3800, 5600), rng.uniform(0.3, 0.8))]
        tau = rng.uniform(1.5, 4.0)
    elif label == "hollow":
        base = [(rng.uniform(450, 900), 1.0), (rng.uniform(1000, 1800), rng.uniform(0.3, 0.7)),
                (rng.uniform(2500, 3500), rng.uniform(0.05, 0.3))]
        tau = rng.uniform(9.0, 28.0)
    else:
        raise ValueError(f"unknown label {label!r}")
    return ring(amp, length_ms, base, tau)


def with_noise(tap: np.ndarray, rng: np.random.Generator, level: float = 0.002,
               pre_ms: int = 10, rate: int = SAMPLE_RATE) -> tuple[np.ndarray, int]:
    """Prepends background, adds noise, and returns the window with the tap's onset index."""
    pre = rate * pre_ms // 1000
    window = rng.normal(0.0, level, pre + len(tap)).astype(np.float32)
    window[pre:] += tap
    return window, pre
