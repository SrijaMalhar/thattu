"""Reconcile several models' labels into one, and score every model against ground truth.

One photo, N votes:
  crack_present  majority vote; agreement = share of votes on the winning side
  crack_pattern  majority among the models that saw a crack
  severity       median among the models that saw a crack
  surface        majority over all votes
  bbox           averaged only when the boxes overlap (mean pairwise IoU >= iou_min), else dropped

Status:
  accepted   agreement >= min_agreement and at least min_votes valid votes
  judged     votes disagreed, and a stronger judge model settled it
  review     votes disagreed and no judge settled it: kept out of training, queued for a human
  unusable   most models said the photo cannot be judged
  incomplete too few valid votes (a model failed or the budget ran out)

Only accepted and judged photos go into the training export.
"""

from __future__ import annotations

import statistics
from collections import Counter
from dataclasses import dataclass, field
from itertools import combinations

from .labels import Label

TRAINABLE = ("accepted", "judged")


def iou(a, b) -> float:
    ix = max(0.0, min(a[2], b[2]) - max(a[0], b[0]))
    iy = max(0.0, min(a[3], b[3]) - max(a[1], b[1]))
    inter = ix * iy
    union = (a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - inter
    return inter / union if union > 0 else 0.0


def _majority(values):
    """Most common value; ties broken by first appearance, so the result is deterministic."""
    counts = Counter(values)
    best = max(counts.values())
    return next(v for v in values if counts[v] == best)


@dataclass
class Consensus:
    status: str
    votes: int
    agreement: float
    label: dict | None
    bbox_agreement: float | None = None
    judge: str | None = None
    dissent: list[str] = field(default_factory=list)

    def to_dict(self) -> dict:
        return {
            "status": self.status, "votes": self.votes, "agreement": round(self.agreement, 3),
            "label": self.label, "bbox_agreement": None if self.bbox_agreement is None else round(self.bbox_agreement, 3),
            "judge": self.judge, "dissent": self.dissent,
        }


def combine(votes: dict[str, Label], min_votes: int = 2, min_agreement: float = 0.66,
            iou_min: float = 0.3) -> Consensus:
    n = len(votes)
    if n < min_votes:
        return Consensus("incomplete", n, 0.0, None)
    labels = list(votes.values())

    usable = _majority([l.image_usable for l in labels])
    if not usable and sum(not l.image_usable for l in labels) * 2 > n:
        return Consensus("unusable", n, sum(not l.image_usable for l in labels) / n, None)

    present_votes = [l.crack_present for l in labels]
    yes = sum(present_votes)
    if yes * 2 == n:
        present, agreement = None, 0.5
    else:
        present = yes * 2 > n
        agreement = (yes if present else n - yes) / n
    dissent = [m for m, l in votes.items() if present is not None and l.crack_present != present]

    if present is None or agreement < min_agreement:
        return Consensus("review", n, agreement, None, dissent=dissent)

    positives = [l for l in labels if l.crack_present] if present else []
    boxes = [l.bbox for l in positives if l.bbox]
    bbox, bbox_agreement = None, None
    if len(boxes) >= 2:
        bbox_agreement = statistics.mean(iou(a, b) for a, b in combinations(boxes, 2))
        if bbox_agreement >= iou_min:
            bbox = [round(statistics.mean(b[i] for b in boxes), 4) for i in range(4)]
    elif len(boxes) == 1 and len(positives) == 1:
        bbox = list(boxes[0])

    agreeing = [l for l in labels if l.crack_present == present]
    label = {
        "crack_present": present,
        "crack_pattern": _majority([l.crack_pattern for l in positives]) if present else "none",
        "severity": int(round(statistics.median(l.severity for l in positives))) if present else 0,
        "surface": _majority([l.surface for l in labels]),
        "bbox": bbox,
        "confidence": round(agreement * statistics.mean(l.confidence for l in agreeing), 3),
    }
    return Consensus("accepted", n, agreement, label, bbox_agreement, dissent=dissent)


def apply_judge(consensus: Consensus, judge_model: str, judged: Label) -> Consensus:
    """A judge's label settles a disputed photo. The judge counts as one more, decisive vote."""
    if consensus.status != "review":
        return consensus
    label = {
        "crack_present": judged.crack_present,
        "crack_pattern": judged.crack_pattern,
        "severity": judged.severity,
        "surface": judged.surface,
        "bbox": list(judged.bbox) if judged.bbox else None,
        "confidence": round(0.5 * judged.confidence + 0.25, 3),  # a judged photo is never fully certain
    }
    if not judged.image_usable:
        return Consensus("unusable", consensus.votes + 1, consensus.agreement, None, judge=judge_model)
    return Consensus("judged", consensus.votes + 1, consensus.agreement, label, judge=judge_model,
                     dissent=consensus.dissent)


@dataclass
class Score:
    tp: int = 0
    fp: int = 0
    tn: int = 0
    fn: int = 0

    def add(self, predicted: bool, truth: bool) -> None:
        if predicted and truth:
            self.tp += 1
        elif predicted:
            self.fp += 1
        elif truth:
            self.fn += 1
        else:
            self.tn += 1

    @property
    def n(self) -> int:
        return self.tp + self.fp + self.tn + self.fn

    def to_dict(self) -> dict:
        n = self.n
        precision = self.tp / (self.tp + self.fp) if self.tp + self.fp else None
        recall = self.tp / (self.tp + self.fn) if self.tp + self.fn else None
        f1 = (2 * precision * recall / (precision + recall)) if precision and recall else None
        r = lambda v: None if v is None else round(v, 4)  # noqa: E731
        return {"n": n, "accuracy": r((self.tp + self.tn) / n) if n else None,
                "precision": r(precision), "recall": r(recall), "f1": r(f1),
                "tp": self.tp, "fp": self.fp, "tn": self.tn, "fn": self.fn}


def score_against_truth(rows: list[dict]) -> dict:
    """Accuracy of each model and of the consensus on photos whose source gives ground truth.

    rows: [{"truth": bool|None, "votes": {model: label dict}, "consensus": consensus dict}]
    """
    per_model: dict[str, Score] = {}
    cons = Score()
    covered = 0
    with_truth = 0
    for row in rows:
        truth = row.get("truth")
        if truth is None:
            continue
        with_truth += 1
        for model, label in (row.get("votes") or {}).items():
            per_model.setdefault(model, Score()).add(bool(label["crack_present"]), truth)
        c = row.get("consensus") or {}
        if c.get("status") in TRAINABLE and c.get("label"):
            covered += 1
            cons.add(bool(c["label"]["crack_present"]), truth)
    return {
        "photos_with_truth": with_truth,
        "consensus_coverage": round(covered / with_truth, 4) if with_truth else None,
        "consensus": cons.to_dict(),
        "models": {m: s.to_dict() for m, s in sorted(per_model.items())},
    }
