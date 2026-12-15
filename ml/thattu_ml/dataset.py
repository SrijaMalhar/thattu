"""Loads labelled tap recordings: data/<label>/<recording>.wav, where label is "solid" or "hollow"."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import resample_poly

from . import SAMPLE_RATE, onsets
from .features import TapFeatures, extract

LABELS = ("solid", "hollow")
PRE_MS = 10
TAP_MS = 80


@dataclass(frozen=True)
class Example:
    features: TapFeatures
    label: int          # 0 = solid, 1 = hollow
    recording: str      # file the tap came from, used to keep folds honest


def read_wav(path: Path) -> np.ndarray:
    """Mono float32 audio at SAMPLE_RATE in -1..1."""
    rate, data = wavfile.read(path)
    if data.dtype.kind == "i":
        data = data.astype(np.float32) / np.iinfo(data.dtype).max
    elif data.dtype.kind == "u":
        data = (data.astype(np.float32) - 128) / 128
    data = data.astype(np.float32)
    if data.ndim > 1:
        data = data.mean(axis=1)
    if rate != SAMPLE_RATE:
        g = np.gcd(rate, SAMPLE_RATE)
        data = resample_poly(data, SAMPLE_RATE // g, rate // g).astype(np.float32)
    return data


def taps_in(audio: np.ndarray) -> list[tuple[np.ndarray, int]]:
    """Cuts one window per detected tap: background before it, then the tap itself."""
    pre = SAMPLE_RATE * PRE_MS // 1000
    length = SAMPLE_RATE * TAP_MS // 1000
    out = []
    for onset in onsets.detect(audio, SAMPLE_RATE):
        start = max(onset - pre, 0)
        window = audio[start:onset + length]
        if len(window) - (onset - start) >= length // 2:
            out.append((window, onset - start))
    return out


def load(root: Path) -> list[Example]:
    examples: list[Example] = []
    for label_idx, label in enumerate(LABELS):
        for path in sorted((root / label).glob("*.wav")):
            for window, onset in taps_in(read_wav(path)):
                examples.append(Example(extract(window, SAMPLE_RATE, onset), label_idx, path.name))
    return examples
