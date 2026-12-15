"""Writes the Python-Kotlin parity fixture used by core's LinearTapModelTest.

    python ml/tools/make_parity_fixture.py

The fixture is a model trained on seeded synthetic taps, plus feature rows and the probabilities
Python computes for them. Kotlin must reproduce every probability.
"""

from __future__ import annotations

import csv
from pathlib import Path

import numpy as np

from thattu_ml import train

OUT = Path(__file__).resolve().parents[2] / "core" / "src" / "test" / "resources" / "parity"


def main() -> None:
    examples = train.synthetic_examples(120, seed=7)
    x = np.stack([e.features.vector() for e in examples])
    model = train.build_model().fit(x, [e.label for e in examples])
    OUT.mkdir(parents=True, exist_ok=True)
    payload = train.export(model, OUT / "tap_model.json")
    with open(OUT / "tap_cases.csv", "w", newline="") as f:
        w = csv.writer(f)
        w.writerow(["centroid_hz", "peak_hz", "low_band_ratio", "decay_ms", "p_hollow"])
        for e in examples[:24]:
            ft = e.features
            w.writerow([repr(ft.centroid_hz), repr(ft.peak_hz), repr(ft.low_band_ratio), repr(ft.decay_ms),
                        repr(train.probability(payload, ft.vector()))])
    print(f"wrote {OUT}")


if __name__ == "__main__":
    main()
