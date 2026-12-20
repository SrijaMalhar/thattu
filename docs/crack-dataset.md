# Crack dataset: spending the AI credits on purpose

Thattu's offline crack detector needs labelled photos. Instead of spending the hackathon's $50 of
reskill-console credits on chat, we spend them on something that outlives the hackathon: a licensed,
multi-model labelled crack-photo dataset that trains the small model running offline on the iQOO 16.

```
openly licensed photos ──> 2 to 3 vision models label each photo (Gemini, Claude, ...)
                                   │  via reskill-console, priced call by call, hard budget cap
                                   ▼
                          consensus: agree ──> accepted
                                     split ──> judge model ──> judged
                                           └─> human review queue (never trained on)
                                   ▼
          export/train|val/crack|no_crack + labels.csv  ──>  small on-device model (finale)
```

## Why this is worth the credits

* **Every label is checked by more than one model.** A photo only enters training when the models
  agree, or a stronger judge model settles the split. Disagreements are kept out and listed.
* **Accuracy is measured, not claimed.** SDNET2018 photos come with ground truth, so every run reports
  each model's accuracy, precision and recall, and the consensus's, on the same photos.
* **Every dollar is accounted for.** `calls.jsonl` logs each call's tokens and cost, `spend.json`
  totals it per model, and the run summary shows it on the Actions page. A hard cap per run means a
  run can never overspend: calls are priced before they are made, and reservations grow if a model
  turns out dearer than estimated. When reskill-console reports a cost itself, that figure is used.
* **Every photo is legal to use.** Only openly licensed photos are fetched, and each one's licence,
  author and source page go into `LICENCES.csv` and `ATTRIBUTION.md`.
* **One shared, citable severity scale.** Models grade cracks on the BRE Digest 251 damage categories
  (0 to 5), the visual scale building surveyors use.

## Photo sources

| Source | What | Licence | Ground truth |
|---|---|---|---|
| `sdnet2018` | 56,000+ crops of cracked and uncracked concrete decks, walls and pavements, Utah State University ([doi:10.15142/T3TD19](https://doi.org/10.15142/T3TD19)) | CC BY 4.0 | yes, from folder names |
| `commons` | Wikimedia Commons file search for cracked walls, plaster, floors, tiles and ceilings | per file: only CC0, public domain, CC BY, CC BY-SA kept | no (the models decide) |
| `folder` | a local folder, e.g. METU "Concrete Crack Images for Classification" ([Mendeley Data](https://data.mendeley.com/datasets/5y9wdsg2zt/2)) | must carry a `licence.json` naming an open licence | from `Positive/` `Negative/` or `crack/` `no_crack/` folders |

Non-commercial (NC) and no-derivatives (ND) licences are rejected, so the trained model can ship in a
commercial product.

## Set up once

In the GitHub repository: **Settings > Secrets and variables > Actions > New repository secret**.
Add two secrets:

| Name | Value |
|---|---|
| `RESKILL_API_KEY` | the reskill-console API key |
| `RESKILL_BASE_URL` | the OpenAI-compatible base URL from the console, usually ending in `/v1` |

The key never appears in chat, in code, in logs or in the uploaded files. GitHub masks it in logs,
and the script scrubs it from any error text the gateway sends back. A test checks that no output file
contains the key.

## Run it

**Actions > Crack dataset (spends AI credits) > Run workflow**, then pick a mode:

1. `list-models` (free): prints the model names the gateway accepts. Copy the exact names.
2. `dry-run` (free, needs no key): fetches the photos and prices the run.
3. `probe` (a few cents): labels 4 photos with every model, to prove each model answers.
4. `label`: the real run. Each run uploads an artifact with the dataset, the spend log and the summary.

Suggested split of the $50 (check with `dry-run` first; prices depend on the models chosen):

| Run | Photos | Models | Cap |
|---|---|---|---|
| probe | 4 | all labellers | $1 |
| benchmark | about 2,000 from `sdnet2018` | 3 labellers, e.g. a Gemini, a Claude and a GPT model | $20 |
| real homes | about 1,500 from `commons` | same 3, plus a judge model for splits | $20 |
| top-up | whatever the rest buys | same | what is left |

With a Gemini Flash model and a Claude Sonnet model, one photo costs about half a US cent; adding a
third labeller and a judge on split votes roughly doubles that.

Thinking models (for example Gemini 2.5) spend output tokens on reasoning. If they return empty answers,
raise `--max-tokens` or pick a non-thinking model.

## Run it locally

```
cd ml
python -m thattu_ml.crackset.run --mode dry-run --sources sdnet2018,commons --max-images 100
RESKILL_API_KEY=... RESKILL_BASE_URL=... python -m thattu_ml.crackset.run --mode label \
    --models gemini-2.0-flash,claude-3-5-sonnet --judge-model gemini-2.5-pro --budget-usd 2
```

The labeller uses only the Python standard library. Tests (`ml/tests/test_crackset_*.py`) mock the
gateway and the photo sources, so they need no key, no network and no credits.

## What a run produces

| File | Contents |
|---|---|
| `SUMMARY.md` | spend per model, label counts, accuracy against ground truth (also on the Actions run page) |
| `spend.json` | the spend log: cap, spent, per-model calls, tokens, cost, and where each cost came from |
| `calls.jsonl` | one line per model call with tokens, cost, latency and the parsed label or error |
| `labels.jsonl` | one line per photo with every model's vote and the consensus |
| `manifest.jsonl`, `LICENCES.csv`, `ATTRIBUTION.md` | provenance and credit for every photo |
| `export/` | `train/` and `val/` folders of `crack` and `no_crack` photos plus `labels.csv` (pattern, BRE 251 severity, surface, box) |

Next step (finale): fine-tune a small image model (for example MobileNet) on `export/`, quantise it,
and run it on the iQOO 16's NPU beside the existing crack-width measurement.
