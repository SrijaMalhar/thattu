import pytest

from thattu_ml.crackset.consensus import apply_judge, combine, iou, score_against_truth
from thattu_ml.crackset.labels import Label


def L(present, pattern="vertical", severity=1, surface="plaster", bbox=(0.1, 0.1, 0.5, 0.9), conf=0.9, usable=True):
    if not present:
        pattern, severity, bbox = "none", 0, None
    return Label(usable, present, pattern, severity, surface, bbox, conf)


def test_unanimous_crack_is_accepted_with_averaged_box():
    c = combine({"gemini": L(True, severity=1, bbox=(0.1, 0.1, 0.5, 0.9)),
                 "claude": L(True, severity=2, bbox=(0.12, 0.1, 0.52, 0.88)),
                 "gpt": L(True, pattern="diagonal", severity=2, bbox=(0.1, 0.12, 0.5, 0.9))})
    assert c.status == "accepted" and c.agreement == 1.0
    assert c.label["crack_pattern"] == "vertical" and c.label["severity"] == 2
    assert c.label["bbox"] == pytest.approx([0.1067, 0.1067, 0.5067, 0.8933], abs=1e-3)
    assert c.bbox_agreement > 0.8


def test_two_of_three_is_enough_and_the_dissenter_is_named():
    c = combine({"a": L(True), "b": L(True), "c": L(False)})
    assert c.status == "accepted" and c.dissent == ["c"] and c.label["crack_present"] is True


def test_split_vote_goes_to_review_then_judge_settles_it():
    c = combine({"gemini": L(True), "claude": L(False)})
    assert c.status == "review" and c.label is None
    judged = apply_judge(c, "gemini-2.5-pro", L(False, conf=1.0))
    assert judged.status == "judged" and judged.label["crack_present"] is False
    assert judged.judge == "gemini-2.5-pro" and judged.votes == 3 and judged.label["confidence"] == 0.75


def test_boxes_that_disagree_are_dropped_not_averaged():
    c = combine({"a": L(True, bbox=(0.0, 0.0, 0.2, 0.2)), "b": L(True, bbox=(0.7, 0.7, 0.9, 0.9))})
    assert c.status == "accepted" and c.label["bbox"] is None and c.bbox_agreement == 0.0


def test_unusable_and_incomplete():
    assert combine({"a": L(False, usable=False), "b": L(False, usable=False)}).status == "unusable"
    assert combine({"a": L(True)}).status == "incomplete"


def test_iou():
    assert iou((0, 0, 1, 1), (0, 0, 1, 1)) == 1.0
    assert iou((0, 0, 0.5, 1), (0.5, 0, 1, 1)) == 0.0
    assert iou((0, 0, 1, 1), (0, 0, 0.5, 1)) == pytest.approx(0.5)


def test_scores_each_model_and_the_consensus_against_truth():
    rows = [
        {"truth": True, "votes": {"a": {"crack_present": True}, "b": {"crack_present": False}},
         "consensus": {"status": "judged", "label": {"crack_present": True}}},
        {"truth": False, "votes": {"a": {"crack_present": True}, "b": {"crack_present": False}},
         "consensus": {"status": "review", "label": None}},
        {"truth": False, "votes": {"a": {"crack_present": False}, "b": {"crack_present": False}},
         "consensus": {"status": "accepted", "label": {"crack_present": False}}},
        {"truth": None, "votes": {"a": {"crack_present": True}}, "consensus": {}},
    ]
    s = score_against_truth(rows)
    assert s["photos_with_truth"] == 3 and s["consensus_coverage"] == pytest.approx(2 / 3, abs=1e-4)
    assert s["models"]["a"]["accuracy"] == pytest.approx(2 / 3, abs=1e-4)
    assert s["models"]["b"]["accuracy"] == pytest.approx(2 / 3, abs=1e-4)
    assert s["consensus"]["accuracy"] == 1.0
