import json

import numpy as np
import pytest

from thattu_ml import train


@pytest.fixture(scope="module")
def examples():
    return train.synthetic_examples(200)


def test_grouped_cross_validation_separates_synthetic_taps(examples):
    report = train.evaluate(examples)
    assert report["accuracy"] > 0.95


def test_exported_json_reproduces_the_model(tmp_path, examples):
    x = np.stack([e.features.vector() for e in examples])
    y = [e.label for e in examples]
    model = train.build_model().fit(x, y)
    payload = train.export(model, tmp_path / "m.json")
    assert json.loads((tmp_path / "m.json").read_text()) == payload
    for row in x[:20]:
        assert train.probability(payload, row) == pytest.approx(model.predict_proba([row])[0, 1], abs=1e-9)


def test_cli_writes_a_model(tmp_path, capsys):
    out = tmp_path / "tap_model.json"
    train.main(["--synthetic", "80", "--out", str(out)])
    assert out.exists()
    assert "accuracy" in capsys.readouterr().out
