<div align="center">

<img src="docs/assets/banner.svg" alt="Thattu: Tap. Prove. Fix. Your phone becomes a home inspector that hears what's behind your walls." width="100%">

<br/>

[![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84?logo=android&logoColor=white)](#5-system-design)
[![On-device](https://img.shields.io/badge/runs-100%25%20on%20device-2BB5A3)](#11-privacy-and-limits)
[![Evidence](https://img.shields.io/badge/evidence-SHA--256%20chain%20%2B%20ECDSA%20P--256-F5B700)](#7-evidence-you-can-verify)
[![Tests](https://img.shields.io/badge/tests-86%20across%203%20languages-6E56CF)](#9-verification)
[![Track](https://img.shields.io/badge/iQOO%20Builders%20Cup-Smart%20Living-0F2C35)](#1-the-problem-the-law-is-on-the-buyers-side-the-evidence-isnt)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

### Your phone becomes a home inspector that hears what's behind your walls.

**Thattu** (ತಟ್ಟು, "tap" in Kannada) turns the sensors in an ordinary Android phone into measuring instruments.<br/>
It finds defects in a new flat, turns each finding into signed evidence, and runs the RERA repair process until the builder fixes it.

**Detect** → **Prove** → **Enforce**

[Try it in 60 seconds](#0-verify-it-in-60-seconds) · [System design](#5-system-design) · [The instruments](#6-the-instruments) · [Evidence](#7-evidence-you-can-verify) · [Decisions](#8-engineering-decisions) · [Roadmap](#10-roadmap)

</div>

---

## 0. Verify it in 60 seconds

Don't take this README's word for anything. Three checks; the first two need only a browser:

| # | Check | Where | What you should see |
|---|---|---|---|
| 1 | Find the two hollow tiles on a blind 3×3 board | [Live demo](#12-run-it) → **Tap test** | The heat-map marks the two tiles over voids |
| 2 | Edit one evidence record after it has been sealed | Live demo → **Evidence** | The QR seal stops verifying, and the broken link is named |
| 3 | Run every rule that makes a decision | `./gradlew :core:test` · `pytest` · `node --test` | 86 tests across Kotlin, Python and JavaScript |

<img src="docs/assets/demo-preview.png" alt="Thattu live demo: blind tile board, floor slope and signed evidence vault" width="100%">

---

## 1. The problem: the law is on the buyer's side, the evidence isn't

New flats in India are often handed over with **hollow tiles, floors that slope the wrong way, cracks and seepage**.

| What RERA Section 14(3) gives the buyer | What the buyer has on handover day |
|---|---|
| Builder must fix structural and workmanship defects | Their eyes and a coin to tap the floor |
| Free of charge, within 30 days | No measurement, no record |
| For defects reported within 5 years of possession | Nothing the builder can't dispute later |

A right is only as strong as the proof behind it. Thattu supplies the proof, and then uses it.

## 2. Who it's for

| User | Moment | What Thattu gives them |
|---|---|---|
| Homebuyer | Handover day | A snag list with measurements, before signing anything |
| Owner | Anytime in the 5-year window | A signed defect notice and a running 30-day clock |
| Tenant | Move-in and move-out | Signed proof of the flat's condition to protect the deposit |
| Housing society | Common areas, many flats | One evidence format across the whole building |
| Builder's QA team | Before handover | Catch defects before buyers do |

**Who pays:** a per-flat inspection for buyers and tenants, and a licence for builders' QA teams and housing societies, who inspect hundreds of units.

## 3. What already exists, and what is new

| Today | Limitation |
|---|---|
| Tapping with a coin by ear | Subjective, leaves no record |
| Professional snagging (thermal camera, moisture meter) | Costly, booked once, report can be disputed |
| Acoustic tap-testing in research | Lab equipment, not in a buyer's hands |
| **Thattu** | **The phone measures, the record is tamper-evident, and the legal follow-up is built in** |

No single piece is unprecedented. The loop is new: **measurement → signed evidence → statutory deadline → re-scan → escalation**, offline, on one phone.

## 4. Meet Tikki

<img align="right" src="docs/assets/tikki.svg" width="150" alt="Tikki the gecko in a hard hat, listening to a floor tile with a stethoscope">

House geckos live on nearly every wall in India and announce themselves with a *tik-tik-tik*.
**Tikki** is Thattu's guide. She taps, she listens, and she walks you through the flat one room at a time,
in the language you speak at home. When the builder's 30 days run out, she has the complaint ready.

<br clear="right"/>

---

## 5. System design

```mermaid
flowchart LR
    subgraph Detect
        T["Tap test<br/>microphone"]
        S["Slope + drain<br/>gravity sensor"]
        C["Cracks, damp, ponding<br/>camera"]
    end
    subgraph Prove
        R["Evidence record<br/>two confidences"]
        H["SHA-256 chain"]
        K["ECDSA seal<br/>StrongBox / TEE key"]
    end
    subgraph Enforce
        N["RERA 14(3) notice"]
        D{"Day 30<br/>re-scan"}
        X["K-RERA complaint"]
    end
    T & S & C --> R --> H --> K --> N --> D
    D -- "fixed" --> F["Closed in the<br/>health timeline"]
    D -- "not fixed" --> X
```

### Three modules, one rule

**Every decision lives in `core`, a plain Kotlin module with no Android dependencies.** The app only moves bytes
between sensors, storage and screen. That makes every rule testable on a laptop, in milliseconds.

| Module | Language | Responsibility |
|---|---|---|
| `core/` | Kotlin (JVM) | Acoustics, slope, evidence chain, RERA clock. Pure functions, unit-tested |
| `app/` | Kotlin, Jetpack Compose | Sensors on demand, Room storage, Keystore signing, WorkManager reminder, UI |
| `ml/` | Python | Feature mirror, dataset loader, grouped cross-validation, model export |
| `docs/demo/` | JavaScript | The same algorithms in a browser, parity-tested against the Kotlin core |

```
app/    feature/ (tiletest, slopetest, evidencevault, rera) · platform/ (audio, sensors, security) · data/ · work/
core/   acoustic/ · slope/ · evidence/ · rera/        + JVM unit tests
ml/     thattu_ml/ (features, onsets, dataset, synth, train) + tests
docs/   live demo · data-collection protocol · finale plan · assets
```

---

