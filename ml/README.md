# Thattu ML

Python tools for the tap model. The features here match the app's Kotlin code
(`core/.../acoustic`) number for number, so a model trained here behaves the same on the phone.

## Setup

```
cd ml
python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
python -m pytest
```

## Data

Record taps as described in [`docs/data-collection.md`](../docs/data-collection.md) and sort them:

```
ml/data/raw/
  solid/   one .wav per recording session, several taps each
  hollow/
```

Raw recordings stay out of git.

## Train

```
python -m thattu_ml.train --data data/raw --out runs/tap_model.json
```

Cross-validation groups taps by recording, so taps from the same session never land in both
training and test folds. The exported JSON holds the scaler and logistic-regression weights; the
app evaluates it directly.

To ship a model in the app, copy it into the app's assets; the app uses it automatically and falls back to the
calibrated baseline when no model is bundled:

```
cp runs/tap_model.json ../app/src/main/assets/tap_model.json
```

`python tools/make_parity_fixture.py` regenerates the fixture that proves Kotlin and Python compute the same
probabilities (`core/.../model/LinearTapModelTest`).

`--synthetic N` trains on generated taps. It only checks that the pipeline runs: synthetic accuracy
says nothing about real floors.

## Crack dataset (reskill-console credits)

`thattu_ml.crackset` labels openly licensed crack photos with several vision models through the
reskill-console gateway, reconciles their votes, logs every call's cost and stops at a hard budget cap.
It runs from the manually triggered **Crack dataset** GitHub Actions workflow, with the key in the
`RESKILL_API_KEY` and `RESKILL_BASE_URL` repository secrets. See [`docs/crack-dataset.md`](../docs/crack-dataset.md).
