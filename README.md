<div align="center">

<img src="docs/assets/banner.svg" alt="Thattu: a phone hears a hollow tile, seals the evidence in a hash chain, and holds the builder to the 30-day RERA deadline." width="100%">

<br/>

[![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84?logo=android&logoColor=white)](#tech-stack)
[![On-device AI](https://img.shields.io/badge/AI-on--device%20%C2%B7%20offline-2BB5A3)](#how-it-works)
[![Evidence](https://img.shields.io/badge/evidence-SHA--256%20%2B%20ECDSA-F5B700)](#signed-evidence)
[![Track](https://img.shields.io/badge/iQOO%20Builders%20Cup-Smart%20Living-0F2C35)](#why-thattu)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![Live demo](https://img.shields.io/badge/live%20demo-open%20on%20your%20phone-F97316)](https://srijamalhar.github.io/thattu/)

**Thattu** (ತಟ್ಟು, "tap" in Kannada) turns an ordinary Android phone into an offline home inspector.<br/>
It finds defects in a flat, records signed proof, and pushes the builder to fix them.

**[Try the live demo](https://srijamalhar.github.io/thattu/)** · [Why](#why-thattu) · [How it works](#how-it-works) · [Demo](#finale-demo) · [Architecture](#architecture) · [Status](#status) · [Run it](#getting-started)

</div>

## Why Thattu

New flats in India are often handed over with **hollow tiles, floors that slope the wrong way, cracks and seepage**.
RERA Section 14(3) makes the builder fix such defects free of charge within 30 days, if they are reported
within five years of possession.

The law is on the buyer's side. The evidence usually isn't. On handover day most buyers have their eyes and a
coin to tap the floor, no record of what they found, and nothing to show the builder later.

Thattu closes that gap with the phone already in their pocket, for homebuyers at handover, owners inside the
five-year window, tenants protecting their deposit, housing societies and builders' own quality teams.

## How it works

Thattu runs one loop: **Detect → Prove → Enforce**.

```mermaid
flowchart LR
    A["Detect<br/>tap, slope, ponding, cracks"] --> B["Prove<br/>hash-chained, signed records"]
    B --> C["Notice<br/>RERA 14(3) defect notice"]
    C --> D{"Day 30<br/>re-scan"}
    D -- fixed --> E["Closed<br/>logged in the health timeline"]
    D -- not fixed --> F["Escalate<br/>K-RERA complaint drafted"]
```

An on-device agent guides the user room by room by voice, picks the next test from the evidence so far,
and scores every finding for severity and confidence.

## Live demo

**[srijamalhar.github.io/thattu](https://srijamalhar.github.io/thattu/)**: open it on a phone, nothing to install.

<img src="docs/assets/demo-preview.png" alt="Thattu live demo: blind tile board, floor slope and signed evidence vault" width="100%">

| Section | What you can do |
| --- | --- |
| Tap test | Find two hidden hollow tiles on a blind 3×3 board, or switch to your real microphone and tap a floor |
| Slope | Measure a floor with your phone's motion sensor, using the 180° turn that cancels sensor error |
| Evidence | Seal the findings with an ECDSA-signed QR code, then tamper with a record and watch verification fail |
| RERA | Run the 30-day clock and get a drafted defect notice or K-RERA complaint from your findings |

The demo runs the same algorithms as the app, ported line for line and checked against the Kotlin
core: identical tap features, identical canonical JSON, and seals the Kotlin verifier accepts.

## What the phone does

No extra hardware. Every sensor becomes an instrument, and every model runs on the phone's NPU.

| Phone part | Becomes | What you get |
| --- | --- | --- |
| Microphone + audio model | Tap-test instrument | Hollow tiles painted on a live camera heat-map |
| Accelerometer + gyroscope | Digital level | Floor slope, and whether wet areas fall toward the drain |
| Camera (video) | Ponding test | Exactly where a poured mug of water pools |
| Camera + vision model | Crack and damp inspector | Crack width against a coin or printed marker |
| Microphone, speaker + local LLM | Voice-guided inspector | Hands-free guidance in Kannada, Hindi or English |
| Hardware-backed key store | Evidence signer | Tamper-evident records and a QR-verifiable report |

## Meet Tikki

<img align="right" src="docs/assets/tikki.svg" width="170" alt="Tikki the gecko in a hard hat, listening to a floor tile with a stethoscope">

House geckos live on nearly every wall in India and announce themselves with a *tik-tik-tik*.
**Tikki** is Thattu's guide: she taps, she listens, and she walks you through the inspection one room
at a time, in the language you speak at home.

When a tile sounds hollow, Tikki marks it. When a floor won't drain, she shows you where the water stops.
When the builder's 30 days run out, she has the complaint ready.

<br clear="right"/>

## Signed evidence

Every finding becomes an evidence record: hashes of the original photo or audio, time, room, measurement,
method and calibration, plus two confidences kept apart on purpose.

| Confidence | Question it answers |
| --- | --- |
| Measurement | Did the phone capture a clean reading? |
| Defect | How strongly does that reading point to a real defect? |

- Records form a **SHA-256 hash chain**: editing, removing or reordering one breaks every link after it.
- The chain's head is **signed with a hardware-backed EC P-256 key** and printed on the report as a **QR seal**.
- Anyone holding the report can rescan the QR, recompute the head and check the signature.

The seal proves the records are intact and where they came from. It does not prove a defect is real; the
confidence scores carry that.

## Finale demo

The jury runs every test, so nothing on stage is pre-recorded.

1. **Blind tile board.** A 3×3 board where two tiles sit over hidden voids. A juror taps anywhere, Thattu paints the map, and we lift the two tiles to show the voids.
2. **Ponding tray.** A tiled tray with a slight dip. Thattu measures the slope, then maps where poured water pools.
3. **Crack card.** A cracked sample with a printed marker, measured and compared with an earlier signed scan.
4. **Signed report.** The snag list and a RERA 14(3) notice in Kannada, with a QR seal a juror can verify.
5. **Venue floor.** A live tap test on the venue's own floor.

## Architecture

```mermaid
flowchart TB
    subgraph app["app · Android (Kotlin, Compose)"]
        UI["Inspection screens"] --> Agent["On-device agent<br/>MediaPipe LLM"]
        UI --> Sensors["Microphone · Camera · Gravity"]
        Agent --> Tools["Fixed toolset"]
    end
    subgraph core["core · pure Kotlin, unit-tested"]
        Acoustic["acoustic<br/>FFT · onsets · features · scorer"]
        Slope["slope<br/>tilt · reversal · drain fall"]
        Evidence["evidence<br/>canonical JSON · hash chain · seal"]
        Rera["rera<br/>14(3) window · 30-day clock"]
    end
    subgraph ml["ml · Python"]
        Train["features · dataset · training"] --> Model["tap_model.json"]
    end
    Sensors --> Acoustic
    Sensors --> Slope
    Tools --> Acoustic & Slope & Evidence & Rera
    Model -.-> Acoustic
```

All decision logic lives in `core`, a plain Kotlin module with no Android dependencies, so every rule is
unit-tested on the JVM. The Python features in `ml` match the Kotlin ones number for number, so a model
trained on a laptop behaves the same on the phone.

```
app/    Android app: feature/ screens, platform/ (mic, sensors, keystore), data/ (Room, DataStore), work/
core/   acoustic · slope · evidence · rera, with JVM unit tests
ml/     tap features, dataset tools and training (Python)
docs/   live web demo (GitHub Pages), data-collection protocol and assets
```

## Tech stack

| Layer | Choice | Why |
| --- | --- | --- |
| App | Kotlin, Jetpack Compose, CameraX | Native sensor access and a fast camera pipeline |
| Spatial | ARCore | Anchors each tap to the floor for the heat-map |
| On-device models | LiteRT on the Snapdragon NPU | Fast, offline and light on battery |
| Agent | MediaPipe LLM Inference, small quantised open model | Voice guidance that chooses the next test |
| Evidence | SHA-256 hash chain, Android Keystore (EC P-256), C2PA | Tamper-evident and verifiable by anyone |
| Training | Python, NumPy, scikit-learn | Features identical to the app's Kotlin |

## Status

Prototype in progress for the iQOO Builders Cup. Core logic is built and tested: **50 Kotlin unit tests,
13 Python tests and 14 JavaScript tests**.

- [x] Tap onset detection, spectrum and per-tap acoustic features
- [x] Hollow-tile scorer with solid-tile calibration and dual confidence
- [x] Floor slope with 180° sensor-offset cancellation, and drain-fall check
- [x] Hash-chained evidence records and a signed QR report seal
- [x] RERA 14(3) liability window and 30-day repair clock
- [x] Python feature mirror, dataset loader and grouped cross-validated training
- [x] Live web demo: blind tap board, microphone taps, slope, evidence vault and RERA clock
- [x] Android app shell: Compose, MVVM, Room, DataStore, WorkManager
- [x] App tap test: unprocessed microphone, calibration, 3×3 heat-map, evidence per tap
- [x] App slope test: gravity sensor, 180° reversal, drain verdict
- [x] App evidence vault: Keystore (StrongBox or TEE) signed QR seal
- [x] App RERA clock: notice, day-30 WorkManager reminder, K-RERA complaint draft, share
- [ ] AR heat-map anchored to the floor, and ponding test with the camera
- [ ] C2PA manifests on captured photos
- [ ] On-device agent with voice guidance in Kannada, Hindi and English
- [ ] Crack and damp vision model
- [ ] Snag list, RERA notice and K-RERA complaint generation

## Getting started

```bash
git clone https://github.com/SrijaMalhar/thattu
cd thattu

# Kotlin core: acoustics, slope, evidence, RERA clock
./gradlew :core:test

# Python: tap features and training
cd ml
pip install -r requirements.txt
python -m pytest
python -m thattu_ml.train --synthetic 400 --out runs/tap_model.json   # pipeline check
cd ..

# Web demo: parity tests, then serve it locally
node --test "docs/demo/test/*.test.js"
python -m http.server --directory docs 8000                         # open http://localhost:8000
```

To train on real taps, record them as described in [docs/data-collection.md](docs/data-collection.md)
and run `python -m thattu_ml.train --data data/raw`.

## Privacy and limits

- **On the phone.** Audio, photos and readings are analysed on the device. Nothing leaves it unless you share a report.
- **A screening tool.** Thattu finds likely defects and documents them. Serious findings should be checked by a qualified engineer.
- **What the camera can't see.** Hidden moisture behind a dry surface still needs a moisture meter.
- **Every floor is different.** Each new floor type starts with a few calibration taps on a tile known to be solid.

---

<div align="center">
<img src="docs/assets/tikki.svg" width="64" alt="Tikki"><br/>
<sub>Built by <a href="https://github.com/SrijaMalhar">Srija Malhar</a> for the iQOO Builders Cup: India Edition · <a href="LICENSE">MIT License</a></sub>
</div>
