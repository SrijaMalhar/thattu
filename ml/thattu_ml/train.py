"""Trains the tap classifier and exports it as small JSON the app can evaluate without a runtime.

    python -m thattu_ml.train --data data/ --out runs/tap_model.json
    python -m thattu_ml.train --synthetic 400 --out runs/tap_model.json   # pipeline check only
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import confusion_matrix
from sklearn.model_selection import GroupKFold, cross_val_predict
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler

from . import SAMPLE_RATE, synth
from .dataset import LABELS, Example
from .features import FEATURE_NAMES, extract


def synthetic_examples(n: int, seed: int = 0) -> list[Example]:
    rng = np.random.default_rng(seed)
    out = []
    for i in range(n):
        label = LABELS[i % 2]
        window, onset = synth.with_noise(synth.varied(label, rng), rng, level=rng.uniform(0.001, 0.01))
        out.append(Example(extract(window, SAMPLE_RATE, onset), i % 2, f"synthetic-{i // 10}"))
    return out


def build_model():
    return make_pipeline(StandardScaler(), LogisticRegression(C=1.0, max_iter=1000))


def evaluate(examples: list[Example], folds: int = 5) -> dict:
    """Cross-validation that never puts taps from the same recording in both train and test."""
    x = np.stack([e.features.vector() for e in examples])
    y = np.array([e.label for e in examples])
    groups = np.array([e.recording for e in examples])
    folds = min(folds, len(set(groups)))
    pred = cross_val_predict(build_model(), x, y, groups=groups, cv=GroupKFold(n_splits=folds))
    cm = confusion_matrix(y, pred, labels=[0, 1])
    return {"accuracy": float(np.mean(pred == y)), "confusion": cm.tolist(), "folds": folds}


def export(model, path: Path) -> dict:
    scaler, clf = model.named_steps["standardscaler"], model.named_steps["logisticregression"]
    payload = {
        "version": 1,
        "features": list(FEATURE_NAMES),
        "transform": "log for centroid_hz, peak_hz, decay_ms; raw low_band_ratio",
        "mean": scaler.mean_.tolist(),
        "scale": scaler.scale_.tolist(),
        "coef": clf.coef_[0].tolist(),
        "intercept": float(clf.intercept_[0]),
    }
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2))
    return payload


def probability(payload: dict, vector: np.ndarray) -> float:
    """Exactly what the app computes from the exported JSON."""
    z = (vector - np.array(payload["mean"])) / np.array(payload["scale"])
    return float(1 / (1 + np.exp(-(z @ np.array(payload["coef"]) + payload["intercept"]))))


def main(argv: list[str] | None = None) -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    src = ap.add_mutually_exclusive_group(required=True)
    src.add_argument("--data", type=Path, help="folder with solid/ and hollow/ recordings")
    src.add_argument("--synthetic", type=int, help="train on N synthetic taps to check the pipeline")
    ap.add_argument("--out", type=Path, default=Path("runs/tap_model.json"))
    args = ap.parse_args(argv)

    if args.data:
        from .dataset import load
        examples = load(args.data)
    else:
        examples = synthetic_examples(args.synthetic)
    if len({e.label for e in examples}) < 2:
        raise SystemExit("need taps from both solid/ and hollow/")

    report = evaluate(examples)
    model = build_model().fit(np.stack([e.features.vector() for e in examples]), [e.label for e in examples])
    export(model, args.out)
    print(f"{len(examples)} taps, grouped {report['folds']}-fold accuracy {report['accuracy']:.3f}")
    print(f"confusion [[solid->solid, solid->hollow], [hollow->solid, hollow->hollow]] = {report['confusion']}")
    print(f"model written to {args.out}")


if __name__ == "__main__":
    main()
