import json

import pytest

from thattu_ml.crackset.labels import LabelError, build_judge_messages, build_messages, parse_label, sniff_mime

JPEG = b"\xff\xd8\xff\xe0" + b"0" * 40
PNG = b"\x89PNG\r\n\x1a\n" + b"0" * 40


def test_parses_fenced_json_with_chatter():
    text = 'Sure!\n```json\n{"image_usable": true, "crack_present": true, "crack_pattern": "diagonal",' \
           ' "severity": 2, "surface": "plaster", "bbox": [0.1, 0.2, 0.6, 0.9], "confidence": 0.92}\n```'
    label = parse_label(text)
    assert label.crack_present and label.crack_pattern == "diagonal" and label.severity == 2
    assert label.bbox == (0.1, 0.2, 0.6, 0.9) and label.surface == "plaster"


def test_no_crack_clears_pattern_severity_and_box():
    label = parse_label('{"crack_present": "false", "crack_pattern": "vertical", "severity": 3, "bbox": [0,0,1,1]}')
    assert (label.crack_present, label.crack_pattern, label.severity, label.bbox) == (False, "none", 0, None)


def test_percent_boxes_unknown_values_and_clamping():
    label = parse_label('{"crack_present": true, "crack_pattern": "zigzag", "severity": 9,'
                        ' "surface": "marble", "bbox": [60, 10, 20, 90], "confidence": 3}')
    assert label.bbox == (0.2, 0.1, 0.6, 0.9)
    assert (label.crack_pattern, label.severity, label.surface, label.confidence) == ("branching", 5, "other", 1.0)


@pytest.mark.parametrize("text", ["no idea", "{not json}", '{"severity": 1}', "[1, 2]"])
def test_rejects_unusable_answers(text):
    with pytest.raises(LabelError):
        parse_label(text)


def test_messages_carry_the_image_as_a_data_url():
    msgs = build_messages(PNG, detail="low")
    part = msgs[1]["content"][1]["image_url"]
    assert part["url"].startswith("data:image/png;base64,") and part["detail"] == "low"
    assert "BRE Digest 251" in msgs[0]["content"]
    assert sniff_mime(JPEG) == "image/jpeg"
    with pytest.raises(LabelError):
        sniff_mime(b"plain text")


def test_judge_sees_each_models_answer():
    a = parse_label('{"crack_present": true, "crack_pattern": "vertical", "severity": 1}')
    b = parse_label('{"crack_present": false}')
    text = build_judge_messages(JPEG, {"gemini": a, "claude": b})[1]["content"][0]["text"]
    assert "gemini" in text and "claude" in text and json.dumps(b.to_dict()) in text
