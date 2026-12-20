"""Label crack photos with several vision models through reskill-console, within a hard budget.

  python -m thattu_ml.crackset.run --mode dry-run --sources sdnet2018,commons --max-images 400 \
      --models gemini-2.0-flash,claude-3-5-sonnet --budget-usd 10

Modes
  list-models  show the models the gateway exposes (costs nothing)
  dry-run      fetch the photos and price the run, without calling any model (no key needed)
  probe        label a handful of photos to check every model answers and see real costs
  label        the full run

The key and base URL come only from the RESKILL_API_KEY and RESKILL_BASE_URL environment variables
(GitHub Actions secrets). Nothing here prints, logs or writes the key.

Outputs in --out:
  manifest.jsonl   every photo with source, licence, author and ground truth
  calls.jsonl      every model call: tokens, cost, latency, and the parsed label or the error
  labels.jsonl     one row per photo: each model's vote and the consensus
  spend.json       the spend log for this run, per model and in total
  SUMMARY.md       the human-readable report (also written to the Actions run summary)
  ATTRIBUTION.md, LICENCES.csv   credit for every photo, as the licences require
  export/          train/ and val/ folders of crack and no_crack photos plus labels.csv, ready to train
"""

from __future__ import annotations

import argparse
import csv
import json
import os
import shutil
import sys
import threading
import zipfile
import zlib
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from itertools import islice
from pathlib import Path

from . import sources as src
from .budget import Budget, BudgetExceeded, PriceTable, estimate_tokens
from .consensus import TRAINABLE, apply_judge, combine, score_against_truth
from .gateway import Gateway, GatewayError
from .labels import SYSTEM_PROMPT, LabelError, build_judge_messages, build_messages, parse_label

FATAL_STATUSES = {401, 402, 403}  # bad key, out of credit, forbidden: stop the whole run
MODEL_DEAD_STATUSES = {400, 404, 422}  # this model name or input is not accepted
TYPICAL_OUTPUT_TOKENS = 110


def parse_args(argv=None):
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--mode", choices=["list-models", "dry-run", "probe", "label"], default="dry-run")
    p.add_argument("--models", default="gemini-2.0-flash,claude-3-5-sonnet",
                   help="comma-separated labeller models, as the gateway names them (two or more)")
    p.add_argument("--judge-model", default="", help="stronger model that settles split votes (optional)")
    p.add_argument("--sources", default="sdnet2018,commons", help="any of: sdnet2018, commons, folder")
    p.add_argument("--folder", default="", help="local folder for the folder source (needs licence.json)")
    p.add_argument("--max-images", type=int, default=200, help="photos in total, split across sources")
    p.add_argument("--budget-usd", type=float, default=5.0, help="hard cap on spend for this run")
    p.add_argument("--out", default="", help="output folder (default runs/crack-<UTC time>)")
    p.add_argument("--cache", default="data/cache", help="where downloaded datasets are kept")
    p.add_argument("--concurrency", type=int, default=4)
    p.add_argument("--max-tokens", type=int, default=250)
    p.add_argument("--image-tokens", type=int, default=800, help="budgeting estimate of tokens per image")
    p.add_argument("--detail", default="", choices=["", "low", "high", "auto"], help="image detail hint")
    p.add_argument("--json-mode", action="store_true", help="ask for response_format json_object")
    p.add_argument("--min-agreement", type=float, default=0.66)
    p.add_argument("--seed", type=int, default=7)
    p.add_argument("--prices", default="", help="price table JSON (default ml/crack_prices.json)")
    p.add_argument("--no-images", action="store_true", help="do not keep the photos in the output")
    p.add_argument("--val-share", type=float, default=0.1)
    args = p.parse_args(argv)
    args.models = [m.strip() for m in args.models.split(",") if m.strip()]
    args.sources = [s.strip().lower() for s in args.sources.split(",") if s.strip()]
    if args.mode in ("probe", "label") and len(set(args.models)) < 2:
        p.error("consensus needs at least two different --models")
    if args.mode == "probe":
        args.max_images = min(args.max_images, 4)
    return args


# ---------- photos ----------

def load_items(args, fetch=src.default_fetch, failures: dict | None = None):
    failures = {} if failures is None else failures
    names = [s for s in args.sources if s in ("sdnet2018", "commons", "folder")]
    unknown = set(args.sources) - set(names)
    if unknown:
        raise SystemExit(f"Unknown source(s): {', '.join(sorted(unknown))}")
    if not names:
        raise SystemExit("Choose at least one source")
    share, extra = divmod(args.max_images, len(names))
    items, seen = [], set()
    for i, name in enumerate(names):
        want = share + (1 if i < extra else 0)
        if want <= 0:
            continue
        if name == "sdnet2018":
            gen = src.sdnet_items(want, Path(args.cache), args.seed, fetch)
        elif name == "commons":
            gen = src.commons_items(want, fetch)
        else:
            if not args.folder:
                raise SystemExit("The folder source needs --folder")
            gen = src.folder_items(Path(args.folder), want, args.seed)
        try:
            for item in islice(gen, want):
                if item.id not in seen:
                    seen.add(item.id)
                    items.append(item)
        except (OSError, ValueError, zipfile.BadZipFile, json.JSONDecodeError) as e:
            # One unreachable source should not waste a run: carry on with the others and say so.
            failures[name] = f"{type(e).__name__}: {e}"[:300]
            print(f"Source {name} failed, continuing without it: {failures[name]}", file=sys.stderr)
    return items


def per_call_estimate(prices: PriceTable, model: str, image_tokens: int, output_tokens: int, judge=False):
    prompt = estimate_tokens(SYSTEM_PROMPT) + image_tokens + 20 + (300 if judge else 0)
    price, known = prices.lookup(model)
    return price.cost(prompt, output_tokens), known


# ---------- the run ----------

class Run:
    def __init__(self, args, gateway, prices: PriceTable, out: Path, env=os.environ):
        self.args, self.gw, self.prices, self.out, self.env = args, gateway, prices, out, env
        self.budget = Budget(args.budget_usd)
        self.lock = threading.Lock()
        self.stop_reason = ""
        self.dead_models: dict[str, str] = {}
        self.observed_max: dict[str, float] = {}  # dearest real call per model, to keep reservations honest
        self.per_model = defaultdict(lambda: Counter())
        self.cost_sources = Counter()
        self.rows: list[dict] = []
        self.calls_file = open(out / "calls.jsonl", "a", encoding="utf-8")
        self.labels_file = open(out / "labels.jsonl", "a", encoding="utf-8")

    def close(self):
        self.calls_file.close()
        self.labels_file.close()

    def _stop(self, reason: str):
        with self.lock:
            if not self.stop_reason:
                self.stop_reason = reason

    def call(self, model: str, item, messages, role: str):
        """One priced model call. Returns a Label, or None when it failed or the budget ran out."""
        if self.stop_reason or model in self.dead_models:
            return None
        estimate, _ = per_call_estimate(self.prices, model, self.args.image_tokens, self.args.max_tokens,
                                        judge=(role == "judge"))
        # If a model has already cost more than our estimate (say, images bill more tokens than assumed),
        # reserve 1.25x its dearest real call instead, so the cap keeps holding with calls in flight.
        estimate = max(estimate, 1.25 * self.observed_max.get(model, 0.0))
        try:
            reservation = self.budget.reserve(estimate)
        except BudgetExceeded as e:
            self._stop(f"budget cap reached: {e}")
            return None
        record = {"time": datetime.now(timezone.utc).isoformat(timespec="seconds"), "image": item.id,
                  "model": model, "role": role}
        try:
            c = self.gw.chat(model, messages, max_tokens=self.args.max_tokens, json_mode=self.args.json_mode)
        except GatewayError as e:
            self.budget.release(reservation)
            record.update(ok=False, status=e.status, error=str(e)[:300], cost_usd=0.0)
            with self.lock:
                self.per_model[model]["errors"] += 1
            if e.status in FATAL_STATUSES:
                self._stop(f"gateway refused the key or credit ({e.status}); stopping")
            elif e.status in MODEL_DEAD_STATUSES:
                with self.lock:
                    self.dead_models.setdefault(model, str(e)[:200])
            self._write(self.calls_file, record)
            return None

        price, known = self.prices.lookup(model)
        if c.reported_cost_usd is not None:
            cost, how = c.reported_cost_usd, "gateway"
        else:
            cost, how = price.cost(c.prompt_tokens, c.completion_tokens), ("price_table" if known else "fallback_price")
        self.budget.settle(reservation, cost)
        record.update(ok=True, served_model=c.model, prompt_tokens=c.prompt_tokens,
                      completion_tokens=c.completion_tokens, cost_usd=round(cost, 6), cost_source=how,
                      latency_s=c.latency_s)
        label = None
        try:
            label = parse_label(c.text)
            record["label"] = label.to_dict()
        except LabelError as e:
            record.update(parse_error=str(e), answer=c.text[:300])
        with self.lock:
            m = self.per_model[model]
            m["calls"] += 1
            m["prompt_tokens"] += c.prompt_tokens
            m["completion_tokens"] += c.completion_tokens
            m["micro_usd"] += int(round(cost * 1_000_000))
            m["latency_ms"] += int(c.latency_s * 1000)
            m["parse_errors"] += 0 if label else 1
            self.cost_sources[how] += 1
            self.observed_max[model] = max(self.observed_max.get(model, 0.0), cost)
        self._write(self.calls_file, record)
        return label

    def _write(self, fh, row):
        with self.lock:
            fh.write(json.dumps(row, ensure_ascii=False) + "\n")
            fh.flush()

    def label_item(self, item):
        if self.stop_reason:
            return
        messages = build_messages(item.data, self.args.detail or None)
        votes = {}
        for model in self.args.models:
            label = self.call(model, item, messages, "labeller")
            if label:
                votes[model] = label
        # A photo left with fewer than two votes (a failed model, or the cap hit mid-photo) is "incomplete".
        consensus = combine(votes, min_votes=2, min_agreement=self.args.min_agreement)
        if consensus.status == "review" and self.args.judge_model and not self.stop_reason:
            judged = self.call(self.args.judge_model, item,
                               build_judge_messages(item.data, votes, self.args.detail or None), "judge")
            if judged:
                consensus = apply_judge(consensus, self.args.judge_model, judged)
        row = {"id": item.id, "source": item.source, "truth": item.truth,
               "votes": {m: l.to_dict() for m, l in votes.items()}, "consensus": consensus.to_dict()}
        with self.lock:
            self.rows.append(row)
        self._write(self.labels_file, row)

    def execute(self, items):
        if self.args.concurrency <= 1:
            for item in items:
                self.label_item(item)
        else:
            with ThreadPoolExecutor(max_workers=self.args.concurrency) as pool:
                list(pool.map(self.label_item, items))
        self.rows.sort(key=lambda r: r["id"])


# ---------- outputs ----------

def write_manifest(out: Path, items, keep_images: bool):
    with open(out / "manifest.jsonl", "w", encoding="utf-8") as fh:
        for item in items:
            fh.write(json.dumps(item.manifest(), ensure_ascii=False) + "\n")
    if keep_images:
        (out / "images").mkdir(exist_ok=True)
        for item in items:
            ext = {"image/png": ".png", "image/webp": ".webp"}.get(_mime(item.data), ".jpg")
            (out / "images" / f"{item.id}{ext}").write_bytes(item.data)
    with open(out / "LICENCES.csv", "w", newline="", encoding="utf-8") as fh:
        w = csv.writer(fh)
        w.writerow(["id", "source", "title", "licence", "licence_url", "author", "source_url"])
        for item in items:
            w.writerow([item.id, item.source, item.title, item.licence, item.licence_url, item.author, item.source_url])
    lines = ["# Photo credits", "",
             "Every photo in this dataset is openly licensed. Credit as the licence requires:", ""]
    by_source = defaultdict(list)
    for item in items:
        by_source[item.source].append(item)
    for source, group in sorted(by_source.items()):
        if source == "commons":
            lines.append("## Wikimedia Commons")
            lines += [f"- [{i.title}]({i.source_url}) by {i.author}, {i.licence}" + (f" ({i.licence_url})" if i.licence_url else "")
                      for i in group]
        else:
            first = group[0]
            lines.append(f"## {source}")
            lines.append(f"{len(group)} photos. {first.author}. {first.licence} ({first.licence_url}). {first.source_url}")
        lines.append("")
    (out / "ATTRIBUTION.md").write_text("\n".join(lines), encoding="utf-8")


def _mime(data: bytes) -> str:
    try:
        from .labels import sniff_mime
        return sniff_mime(data)
    except Exception:
        return "image/jpeg"


def export_training(out: Path, rows, val_share: float) -> Counter:
    """ImageFolder layout (train|val / crack|no_crack) plus labels.csv with severity, pattern and box."""
    counts = Counter()
    images = out / "images"
    if not images.exists():
        return counts
    files = {p.stem: p for p in images.iterdir()}
    export = out / "export"
    with_rows = []
    for row in rows:
        c = row["consensus"]
        if c["status"] not in TRAINABLE or row["id"] not in files:
            continue
        split = "val" if (zlib.crc32(row["id"].encode()) % 1000) < val_share * 1000 else "train"
        cls = "crack" if c["label"]["crack_present"] else "no_crack"
        dest = export / split / cls
        dest.mkdir(parents=True, exist_ok=True)
        shutil.copy2(files[row["id"]], dest / files[row["id"]].name)
        counts[f"{split}/{cls}"] += 1
        box = c["label"]["bbox"] or ["", "", "", ""]
        with_rows.append([f"{split}/{cls}/{files[row['id']].name}", split, int(c["label"]["crack_present"]),
                          c["label"]["crack_pattern"], c["label"]["severity"], c["label"]["surface"], *box,
                          c["label"]["confidence"], c["status"]])
    if with_rows:
        with open(export / "labels.csv", "w", newline="", encoding="utf-8") as fh:
            w = csv.writer(fh)
            w.writerow(["path", "split", "crack", "pattern", "severity_bre251", "surface",
                        "x0", "y0", "x1", "y1", "confidence", "status"])
            w.writerows(with_rows)
    return counts


def build_spend(run: Run) -> dict:
    models = {}
    for model, m in sorted(run.per_model.items()):
        calls = m["calls"]
        models[model] = {
            "calls": calls, "errors": m["errors"], "parse_errors": m["parse_errors"],
            "prompt_tokens": m["prompt_tokens"], "completion_tokens": m["completion_tokens"],
            "cost_usd": round(m["micro_usd"] / 1_000_000, 6),
            "avg_latency_s": round(m["latency_ms"] / calls / 1000, 2) if calls else None,
        }
    return {
        "budget_cap_usd": run.budget.cap,
        "spent_usd": round(run.budget.spent, 6),
        "remaining_usd": round(run.budget.cap - run.budget.spent, 6),
        "billed_calls": run.budget.calls,
        "cost_sources": dict(run.cost_sources),
        "models": models,
        "stopped_early": run.stop_reason or None,
        "disabled_models": run.dead_models,
    }


def render_summary(meta: dict, spend: dict, statuses: Counter, scores: dict, exported: Counter) -> str:
    total = sum(statuses.values())
    trainable = sum(statuses[s] for s in TRAINABLE)
    lines = [
        "# Crack dataset run",
        "",
        f"Run {meta['run']} at {meta['started']} UTC. Mode `{meta['mode']}`. Models: "
        + ", ".join(f"`{m}`" for m in meta["models"]) + (f". Judge: `{meta['judge']}`" if meta["judge"] else "") + ".",
        "",
        "## Spend",
        "",
        f"**${spend['spent_usd']:.4f} spent** of a ${spend['budget_cap_usd']:.2f} cap over {spend['billed_calls']} billed calls."
        + (f" Cost per trainable label: ${spend['spent_usd'] / trainable:.4f}." if trainable else ""),
        "",
        "| Model | Calls | Errors | Prompt tokens | Output tokens | Cost (USD) | Avg latency |",
        "|---|---:|---:|---:|---:|---:|---:|",
    ]
    for model, m in spend["models"].items():
        lines.append(f"| `{model}` | {m['calls']} | {m['errors'] + m['parse_errors']} | {m['prompt_tokens']:,} | "
                     f"{m['completion_tokens']:,} | {m['cost_usd']:.4f} | "
                     f"{'' if m['avg_latency_s'] is None else str(m['avg_latency_s']) + ' s'} |")
    src_note = ", ".join(f"{k}: {v}" for k, v in spend["cost_sources"].items()) or "none"
    lines += ["", f"Where each cost came from: {src_note}. `gateway` means reskill-console reported it; "
              "`price_table` means tokens times ml/crack_prices.json."]
    if spend["stopped_early"]:
        lines += ["", f"Stopped early: {spend['stopped_early']}"]
    if spend["disabled_models"]:
        lines += ["", "Models the gateway refused: " + "; ".join(f"`{k}` ({v})" for k, v in spend["disabled_models"].items())]
    lines += ["", "## Labels", "", f"{total} photos: " + ", ".join(f"{k} {v}" for k, v in sorted(statuses.items())) + "."]
    if exported:
        lines.append("Training export: " + ", ".join(f"{k} {v}" for k, v in sorted(exported.items())) + ".")
    if scores.get("photos_with_truth"):
        lines += ["", "## Accuracy against ground truth", "",
                  f"{scores['photos_with_truth']} photos have ground truth from their source. "
                  f"The consensus labelled {scores['consensus_coverage']:.0%} of them.", "",
                  "| Labeller | Photos | Accuracy | Precision | Recall | F1 |", "|---|---:|---:|---:|---:|---:|"]
        fmt = lambda v: "" if v is None else f"{v:.1%}"  # noqa: E731
        for name, s in list(scores["models"].items()) + [("consensus", scores["consensus"])]:
            label = "**consensus**" if name == "consensus" else f"`{name}`"
            lines.append(f"| {label} | {s['n']} | {fmt(s['accuracy'])} | {fmt(s['precision'])} | {fmt(s['recall'])} | {fmt(s['f1'])} |")
    return "\n".join(lines) + "\n"


# ---------- entry points ----------

def dry_run(args, items, prices: PriceTable) -> str:
    per_image_typ = per_image_max = 0.0
    unknown = []
    for model in args.models:
        typ, known = per_call_estimate(prices, model, args.image_tokens, TYPICAL_OUTPUT_TOKENS)
        worst, _ = per_call_estimate(prices, model, args.image_tokens, args.max_tokens)
        per_image_typ += typ
        per_image_max += worst
        if not known:
            unknown.append(model)
    n = len(items)
    affordable = int(args.budget_usd // per_image_max) if per_image_max else 0
    truth = sum(i.truth is not None for i in items)
    licences = Counter(i.licence for i in items)
    lines = [
        "# Crack dataset dry run (no model was called)", "",
        f"Fetched {n} photos ({truth} with ground truth) from: {', '.join(args.sources)}.",
        "Licences: " + ", ".join(f"{k} x{v}" for k, v in licences.most_common()) + ".", "",
        f"Estimated cost per photo across {len(args.models)} models: about ${per_image_typ:.4f}, "
        f"at most ${per_image_max:.4f}.",
        f"This run: about ${per_image_typ * n:.2f}, at most ${per_image_max * n:.2f}. "
        f"A ${args.budget_usd:.2f} cap covers at least {affordable} photos.",
    ]
    if unknown:
        lines.append("No price for " + ", ".join(f"`{m}`" for m in unknown) +
                     " in the price table, so the high fallback price is assumed.")
    return "\n".join(lines) + "\n"


def emit_summary(text: str, out: Path | None, env):
    print(text)
    if out:
        (out / "SUMMARY.md").write_text(text, encoding="utf-8")
    step = env.get("GITHUB_STEP_SUMMARY")
    if step:
        with open(step, "a", encoding="utf-8") as fh:
            fh.write(text + "\n")


def main(argv=None, env=None, transport=None, fetch=None) -> int:
    env = os.environ if env is None else env
    args = parse_args(argv)
    prices = PriceTable.load(args.prices or None)
    started = datetime.now(timezone.utc)

    if args.mode == "list-models":
        gw = Gateway(env.get("RESKILL_BASE_URL", ""), env.get("RESKILL_API_KEY", ""), transport)
        models = gw.list_models()
        emit_summary("# Models on the gateway\n\n" + "\n".join(f"- `{m}`" for m in models) + "\n", None, env)
        return 0

    out = Path(args.out or f"runs/crack-{started:%Y%m%dT%H%M%SZ}")
    out.mkdir(parents=True, exist_ok=True)
    failures: dict[str, str] = {}
    items = load_items(args, fetch or src.default_fetch, failures)
    write_manifest(out, items, keep_images=not args.no_images)
    failed_note = "".join(f"\nSource `{k}` could not be read: {v}\n" for k, v in failures.items())
    if not items:
        emit_summary("# Crack dataset run\n\nNo photos were found, so nothing was spent.\n" + failed_note, out, env)
        return 1

    if args.mode == "dry-run":
        emit_summary(dry_run(args, items, prices) + failed_note, out, env)
        return 0

    gw = Gateway(env.get("RESKILL_BASE_URL", ""), env.get("RESKILL_API_KEY", ""), transport)
    run = Run(args, gw, prices, out, env)
    try:
        run.execute(items)
    finally:
        run.close()
    spend = build_spend(run)
    statuses = Counter(r["consensus"]["status"] for r in run.rows)
    scores = score_against_truth(run.rows)
    exported = export_training(out, run.rows, args.val_share)
    meta = {"run": out.name, "started": started.strftime("%Y-%m-%d %H:%M"), "mode": args.mode,
            "models": args.models, "judge": args.judge_model}
    (out / "spend.json").write_text(json.dumps({**meta, **spend}, indent=2), encoding="utf-8")
    (out / "summary.json").write_text(json.dumps({**meta, "spend": spend, "statuses": dict(statuses),
                                                  "accuracy": scores, "export": dict(exported)}, indent=2),
                                      encoding="utf-8")
    emit_summary(render_summary(meta, spend, statuses, scores, exported) + failed_note, out, env)
    return 0 if run.budget.calls else 2


if __name__ == "__main__":
    sys.exit(main())
