"""End-to-end runs against a fake gateway: no key, no network, no credits."""

import base64
import json
from pathlib import Path

import pytest

from thattu_ml.crackset import run

KEY = "sk-live-NEVER-WRITE-ME"
ENV = {"RESKILL_API_KEY": KEY, "RESKILL_BASE_URL": "https://gw.example/v1"}
JPEG = b"\xff\xd8\xff\xe0"


def make_folder(tmp_path, n_pos=4, n_neg=4):
    root = tmp_path / "photos"
    for cls, n in (("Positive", n_pos), ("Negative", n_neg)):
        (root / cls).mkdir(parents=True)
        for i in range(n):
            (root / cls / f"{i}.jpg").write_bytes(JPEG + f"{cls}{i}".encode())
    (root / "licence.json").write_text(json.dumps({
        "licence": "CC BY 4.0", "licence_url": "https://creativecommons.org/licenses/by/4.0/",
        "author": "Özgenel, Ç.F. (2019)", "source_url": "https://doi.org/10.17632/5y9wdsg2zt.2"}))
    return root


def answer(present, severity=1, bbox=(0.2, 0.1, 0.4, 0.9)):
    return json.dumps({"image_usable": True, "crack_present": present, "crack_pattern": "vertical" if present else "none",
                       "severity": severity if present else 0, "surface": "concrete",
                       "bbox": list(bbox) if present else None, "confidence": 0.9})


class FakeGateway:
    """Each model answers from the photo's bytes: 'good' models are right, 'contrarian' says the opposite."""

    def __init__(self, behaviour, cost=None, fail=None):
        self.behaviour, self.cost, self.fail = behaviour, cost, fail or {}
        self.calls = []

    def __call__(self, method, url, headers, body, timeout):
        assert headers["Authorization"] == f"Bearer {KEY}"
        if method == "GET":
            return 200, {}, json.dumps({"data": [{"id": m} for m in self.behaviour]}).encode()
        req = json.loads(body)
        model = req["model"]
        self.calls.append(model)
        if model in self.fail:
            return self.fail[model], {}, b'{"error": "nope"}'
        image_url = req["messages"][1]["content"][1]["image_url"]["url"]
        photo = base64.b64decode(image_url.split(",", 1)[1])
        truth = b"Positive" in photo
        mode = self.behaviour[model]
        present = truth if mode == "good" else (not truth if mode == "contrarian" else True)
        if mode == "judge":
            present = truth
        usage = {"prompt_tokens": 900, "completion_tokens": 80}
        if self.cost is not None:
            usage["cost"] = self.cost
        return 200, {}, json.dumps({"model": model, "choices": [{"message": {"content": answer(present)}}],
                                    "usage": usage}).encode()


def args_for(tmp_path, folder, *extra):
    return ["--mode", "label", "--sources", "folder", "--folder", str(folder), "--out", str(tmp_path / "out"),
            "--concurrency", "1", "--max-images", "8", *extra]


def read_jsonl(path):
    return [json.loads(l) for l in Path(path).read_text().splitlines() if l.strip()]


def test_full_run_writes_dataset_spend_log_and_never_the_key(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"gemini-2.0-flash": "good", "claude-3-5-sonnet": "good"})
    step = tmp_path / "step.md"
    code = run.main(args_for(tmp_path, folder, "--models", "gemini-2.0-flash,claude-3-5-sonnet", "--budget-usd", "1"),
                    env={**ENV, "GITHUB_STEP_SUMMARY": str(step)}, transport=fake)
    out = tmp_path / "out"
    assert code == 0 and len(fake.calls) == 16

    labels = read_jsonl(out / "labels.jsonl")
    assert len(labels) == 8 and all(r["consensus"]["status"] == "accepted" for r in labels)
    assert all(r["consensus"]["label"]["crack_present"] == r["truth"] for r in labels)

    spend = json.loads((out / "spend.json").read_text())
    flash = 900 * 0.10 / 1e6 + 80 * 0.40 / 1e6
    sonnet = 900 * 3.0 / 1e6 + 80 * 15.0 / 1e6
    assert spend["spent_usd"] == pytest.approx(8 * (flash + sonnet), rel=1e-4)
    assert spend["billed_calls"] == 16 and spend["cost_sources"] == {"price_table": 16}
    assert spend["models"]["claude-3-5-sonnet"]["prompt_tokens"] == 8 * 900

    summary = json.loads((out / "summary.json").read_text())
    assert summary["accuracy"]["consensus"]["accuracy"] == 1.0
    assert summary["export"]["train/crack"] + summary["export"].get("val/crack", 0) == 4
    assert (out / "export" / "labels.csv").read_text().startswith("path,split,crack,pattern,severity_bre251")
    assert "Özgenel" in (out / "ATTRIBUTION.md").read_text()
    assert "CC BY 4.0" in (out / "LICENCES.csv").read_text()
    assert "spent" in step.read_text() and "Accuracy against ground truth" in step.read_text()

    for f in out.rglob("*"):
        if f.is_file():
            assert KEY.encode() not in f.read_bytes(), f"key leaked into {f}"
    assert KEY not in step.read_text()


def test_budget_cap_stops_the_run_before_overspending(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"a": "good", "b": "good"}, cost=0.01)
    run.main(args_for(tmp_path, folder, "--models", "a,b", "--budget-usd", "0.05",
                      "--prices", str(write_prices(tmp_path))), env=ENV, transport=fake)
    spend = json.loads((tmp_path / "out" / "spend.json").read_text())
    assert spend["spent_usd"] <= 0.05 and "budget cap" in spend["stopped_early"]
    assert spend["cost_sources"].get("gateway") == spend["billed_calls"]
    assert len(fake.calls) < 16


def write_prices(tmp_path):
    p = tmp_path / "prices.json"
    p.write_text(json.dumps({"fallback": {"input_per_mtok": 1, "output_per_mtok": 1},
                             "models": {"a": {"input_per_mtok": 5, "output_per_mtok": 15},
                                        "b": {"input_per_mtok": 5, "output_per_mtok": 15}}}))
    return p


def test_disagreement_goes_to_the_judge_and_is_scored(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"good": "good", "contrarian": "contrarian", "boss": "judge"})
    run.main(args_for(tmp_path, folder, "--models", "good,contrarian", "--judge-model", "boss", "--budget-usd", "1"),
             env=ENV, transport=fake)
    summary = json.loads((tmp_path / "out" / "summary.json").read_text())
    assert summary["statuses"] == {"judged": 8}
    acc = summary["accuracy"]
    assert acc["models"]["good"]["accuracy"] == 1.0 and acc["models"]["contrarian"]["accuracy"] == 0.0
    assert acc["consensus"]["accuracy"] == 1.0 and fake.calls.count("boss") == 8


def test_without_a_judge_disagreements_stay_out_of_training(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"good": "good", "contrarian": "contrarian"})
    run.main(args_for(tmp_path, folder, "--models", "good,contrarian"), env=ENV, transport=fake)
    summary = json.loads((tmp_path / "out" / "summary.json").read_text())
    assert summary["statuses"] == {"review": 8} and summary["export"] == {}


def test_bad_key_stops_at_once(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"a": "good", "b": "good"}, fail={"a": 401})
    code = run.main(args_for(tmp_path, folder, "--models", "a,b"), env=ENV, transport=fake)
    spend = json.loads((tmp_path / "out" / "spend.json").read_text())
    assert code == 2 and fake.calls == ["a"] and "401" in spend["stopped_early"] and spend["spent_usd"] == 0


def test_unknown_model_is_disabled_and_the_rest_carry_on(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"a": "good", "b": "good", "typo": "good"}, fail={"typo": 404})
    run.main(args_for(tmp_path, folder, "--models", "a,b,typo"), env=ENV, transport=fake)
    spend = json.loads((tmp_path / "out" / "spend.json").read_text())
    assert "typo" in spend["disabled_models"] and fake.calls.count("typo") == 1
    labels = read_jsonl(tmp_path / "out" / "labels.jsonl")
    assert all(r["consensus"]["status"] == "accepted" for r in labels)


def test_dry_run_needs_no_key_and_calls_nothing(tmp_path, capsys):
    folder = make_folder(tmp_path)
    code = run.main(["--mode", "dry-run", "--sources", "folder", "--folder", str(folder), "--out", str(tmp_path / "out"),
                     "--models", "gemini-2.0-flash,mystery-model", "--budget-usd", "10"], env={}, transport=None)
    text = (tmp_path / "out" / "SUMMARY.md").read_text()
    assert code == 0 and "no model was called" in text and "8 photos (8 with ground truth)" in text
    assert "`mystery-model`" in text and not (tmp_path / "out" / "calls.jsonl").exists()


def test_list_models_and_parallel_run(tmp_path, capsys):
    fake = FakeGateway({"gemini-2.0-flash": "good", "claude-3-5-sonnet": "good"})
    assert run.main(["--mode", "list-models"], env=ENV, transport=fake) == 0
    assert "`claude-3-5-sonnet`" in capsys.readouterr().out
    folder = make_folder(tmp_path, 10, 10)
    run.main(["--mode", "label", "--sources", "folder", "--folder", str(folder), "--out", str(tmp_path / "out"),
              "--models", "gemini-2.0-flash,claude-3-5-sonnet", "--concurrency", "6", "--max-images", "20"],
             env=ENV, transport=fake)
    assert len(read_jsonl(tmp_path / "out" / "labels.jsonl")) == 20


def test_probe_is_small_and_consensus_needs_two_models(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"a": "good", "b": "good"})
    run.main(["--mode", "probe", "--sources", "folder", "--folder", str(folder), "--out", str(tmp_path / "out"),
              "--models", "a,b", "--concurrency", "1"], env=ENV, transport=fake)
    assert len(fake.calls) == 8
    with pytest.raises(SystemExit):
        run.parse_args(["--mode", "label", "--models", "only-one"])


def test_reservations_learn_from_calls_dearer_than_the_estimate(tmp_path):
    folder = make_folder(tmp_path)
    fake = FakeGateway({"a": "good", "b": "good"}, cost=0.03)  # each call costs ~3x the price-table estimate
    run.main(args_for(tmp_path, folder, "--models", "a,b", "--budget-usd", "0.2",
                      "--prices", str(write_prices(tmp_path))), env=ENV, transport=fake)
    spend = json.loads((tmp_path / "out" / "spend.json").read_text())
    assert spend["spent_usd"] <= 0.2 + 1e-9 and spend["stopped_early"]


def test_a_broken_source_is_skipped_and_reported(tmp_path):
    folder = make_folder(tmp_path)

    def fetch(url):
        return b"<html>please sign in</html>"

    code = run.main(["--mode", "dry-run", "--sources", "sdnet2018,folder", "--folder", str(folder),
                     "--cache", str(tmp_path / "cache"), "--out", str(tmp_path / "out"), "--max-images", "8"],
                    env={}, fetch=fetch)
    text = (tmp_path / "out" / "SUMMARY.md").read_text()
    assert code == 0 and "Source `sdnet2018` could not be read" in text and "4 photos" in text
    assert not (tmp_path / "cache" / "SDNET2018.zip").exists()


def test_workflow_reads_the_secrets_the_script_expects():
    wf = (Path(__file__).resolve().parents[2] / ".github" / "workflows" / "crack-dataset.yml").read_text()
    assert "RESKILL_API_KEY: ${{ secrets.RESKILL_API_KEY }}" in wf
    assert "RESKILL_BASE_URL: ${{ secrets.RESKILL_BASE_URL }}" in wf
    assert "workflow_dispatch" in wf and "pull_request" not in wf and "push:" not in wf  # never runs by itself
    assert "echo $RESKILL" not in wf and "set -x" not in wf
