<div align="center">

<img src="docs/assets/banner.svg" alt="Thattu: Tap. Prove. Fix. Your phone becomes a home inspector that hears what's behind your walls." width="100%">

<br/>

[![Track](https://img.shields.io/badge/iQOO%20Builders%20Cup-Smart%20Living-F5B700)](#2-who-its-for)
[![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84?logo=android&logoColor=white)](#5-system-design)
[![On-device](https://img.shields.io/badge/measurements%20%2B%20evidence-100%25%20on%20device-2BB5A3)](#11-privacy-and-limits)
[![Evidence](https://img.shields.io/badge/evidence-SHA--256%20chain%20%2B%20ECDSA%20P--256-F5B700)](#7-evidence-you-can-verify)
[![Build](https://github.com/SrijaMalhar/thattu/actions/workflows/android.yml/badge.svg)](https://github.com/SrijaMalhar/thattu/actions/workflows/android.yml)
[![Tests](https://img.shields.io/badge/tests-320%20across%203%20languages-6E56CF)](#9-verification)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

### Your phone becomes a home inspector that hears what's behind your walls.

**Thattu** (ತಟ್ಟು, "tap" in Kannada) turns the sensors in an ordinary Android phone into measuring instruments.<br/>
It finds defects in a new flat, turns each finding into signed evidence, and runs the RERA repair process until the builder fixes it.

**Detect** → **Prove** → **Enforce** · in English, ಕನ್ನಡ and हिन्दी

**Karnataka RERA has issued 2,338 recovery orders against builders, and only 291 buyers have ever been paid** ([Deccan Herald](https://www.deccanherald.com/india/karnataka/bengaluru/rera-orders-rarely-translate-into-relief-homebuyers-left-in-limbo-in-bengaluru-3898170)).
Thattu gets defects fixed on handover day, before RERA. **Rs 499 per flat report** for buyers; a yearly licence for housing societies and builder QA teams ([pricing](https://srijamalhar.github.io/thattu/business.html)).

### Judging? Start here

Two minutes, no account, no internet. [JUDGES.md](JUDGES.md) has the same path with a QR code to install.

| | Link |
|---|---|
| **Install the app** | [Latest release APK](https://github.com/SrijaMalhar/thattu/releases/latest), with its SHA-256 and the permission list in the notes |
| **Demo on a real phone** | Demo video: added with the Round 2 submission |
| **Team video** | Team video: added with the Round 2 submission |
| **Pitch deck** | Deck: added with the Round 2 submission |
| **No phone at hand?** | [Live web demo](https://srijamalhar.github.io/thattu/) and the [60-second verifier tour](https://srijamalhar.github.io/thattu/walkthrough.html) |

1. **Turn on airplane mode**, install the APK and open **Built for iQOO 16**: it reads the chip, sensors and cameras and runs a live speed test.
2. **Tap test**: calibrate on a solid tile with 3 taps, then knock on a few tiles. Each verdict shows why bars and lands in the sealed evidence vault.
3. **Break the seal**: open the [report verifier](https://srijamalhar.github.io/thattu/verify.html), load the sample report, edit one record and watch the seal fail.

[![No INTERNET permission](https://img.shields.io/badge/permissions-no%20INTERNET-2BB5A3)](.github/workflows/android.yml) The app cannot upload anything: its manifest asks only for the microphone, camera, notifications, vibration and high-rate motion sensors. `aapt2 dump permissions thattu-v0.2.0-round2.apk | grep INTERNET` prints nothing, and [every build fails](.github/workflows/android.yml) if a library ever adds it. The only cloud AI in the project is the optional notice polisher and explainer on the **web demo**, which call the hackathon's reskill-console gateway with your own key. The app never does.

<img src="docs/assets/stats.svg" alt="Measured so far: 400 of 400 hidden voids found on 200 simulated blind boards, 3,000 of 3,000 forgeries caught, crack width within 0.33 mm on the printed card, 320 tests, 0 bytes uploaded" width="100%">

<table><tr>
<td align="center"><b>320</b><br/><sub>tests in Kotlin, Python, JS</sub></td>
<td align="center"><b>3,000 / 3,000</b><br/><sub>random forgeries caught</sub></td>
<td align="center"><b>1e-12</b><br/><sub>Kotlin–Python–JS parity</sub></td>
<td align="center"><b>100 · 100 · 100 · 100</b><br/><sub>Lighthouse, live demo</sub></td>
<td align="center"><b>Being measured</b><br/><sub>real-floor tap accuracy (<a href="#9-verification">why</a>)</sub></td>
</tr></table>

[Try it in 60 seconds](#0-verify-it-in-60-seconds) · [System design](#5-system-design) · [The instruments](#6-the-instruments) · [Evidence](#7-evidence-you-can-verify) · [Decisions](#8-engineering-decisions) · [Business](#2-who-its-for) · [Roadmap](#10-roadmap)

</div>

---

## 0. Verify it in 60 seconds

Don't take this README's word for anything. In a hurry, watch the [60-second guided tour](https://srijamalhar.github.io/thattu/walkthrough.html): it opens a sealed report, shows every check pass, edits one record and shows the seal catch it, with no setup. Or run the three checks yourself; the first two need only a browser:

| # | Check | Where | What you should see |
|---|---|---|---|
| 1 | Find the two hollow tiles on a blind 3×3 board | [Live demo](https://srijamalhar.github.io/thattu/) → **Tap test** | The heat-map marks the two tiles over voids |
| 2 | Edit one evidence record after it has been sealed | Live demo → **Evidence**, or the [report verifier](https://srijamalhar.github.io/thattu/verify.html) → **Try a sample report** → **Edit a record** | The seal stops verifying, and the broken link is named |
| 3 | Run every rule that makes a decision | `./gradlew :core:test` · `pytest` · `node --test` | 320 tests across Kotlin, Python and JavaScript |

<img src="docs/assets/demo-preview.png" alt="Thattu live demo: blind tile board, floor slope and signed evidence vault" width="100%">

---

## The phone is the instrument

### Mobile relevance: every phone part has a job

| Phone part | What Thattu uses it for | Where |
|---|---|---|
| Microphone, `UNPROCESSED` source | Tap acoustics: the ring of a tile over a void, without noise suppression flattening it | Tap test, Haptic Hammer |
| Gravity sensor and accelerometer, up to the fastest rate | Floor slope and drain fall, with a 180° reversal that cancels sensor offset | Slope and drain check |
| Camera (50 MP main and 3x periscope on the iQOO 16) | Crack width against a coin or the printed card; water pooling after a pour | Crack meter, ponding |
| Android Keystore, StrongBox and key attestation | Every finding is hash-chained and signed by a key that never leaves the security chip | Evidence vault, PDF and QR seal |
| Satellite and network time | Report dates that cannot be faked by changing the phone clock | Trusted time |
| Vibration motor with amplitude control | Haptic feedback on each tap, and the Haptic Hammer that strikes the tile itself | Tap test, Hammer spike |
| WorkManager | The 30-day RERA repair clock, the only background job in the app | RERA notice |
| Thermal and battery APIs | The cost of each inspection in mAh and degrees, shown on the room card | Perf ledger |
| Snapdragon NPU (Hexagon), or Gemini Nano through AICore | On-device model path picked at runtime; any model answer must pass the fact firewall | Built for iQOO 16, explainer |

Open **Built for iQOO 16** in the app to see each row for your own phone, with a live sensor-rate and speed test.

### What's real

No judge should have to guess what has run where.

| Instrument | Status | Evidence |
|---|---|---|
| Tap test (features, scorer, why bars) | Tested on the computer and in the browser; real-floor run pending on the phone | 29 Kotlin tests, parity with JS to 1e-12, 200 simulated blind boards |
| Slope and drain fall | Tested on the computer | 10 tests including 180° reversal |
| Crack meter | Tested on the computer against the printed card | Within 0.33 mm from crack B up ([kit](docs/kit/README.md)) |
| Ponding tracker | Tested on the computer | Fixed scenes shared with the demo |
| Evidence chain, seal, PDF report | Tested on the computer and on Android 14 in CI | 3,000 of 3,000 forgeries caught; every screen opened on an emulator per push |
| Witness co-sign from a second phone | Tested on the computer and in the browser; two-phone run pending | The [verifier](https://srijamalhar.github.io/thattu/verify.html) shows "2 independent keys" on a sample co-signed in Kotlin |
| Key attestation | Tested on the computer | Chain to Google's attestation roots, challenge and boot state checked |
| Trusted time | Tested on the computer | Clock wound back or set ahead is caught |
| Same-tile re-scan matching | Tested on the computer on synthetic granite | 0 of 40 impostor tiles pass |
| Built for iQOO 16 readiness | Rules tested on the computer, screen opened on Android 14 in CI | 7 tests |
| Guarded on-device explainer | Rules engine works today; model backends planned | 500 random flats, every rule answer passes the fact firewall |
| Haptic Hammer | Built, phone-only, not yet run on real tiles | Pre-registered gate in the spike |
| Tap model on the NPU, on-device LLM, voice, AR heat map | Planned for the 30-hour finale on the iQOO 16 | [Finale plan](docs/finale-plan.md) |

### Measured on a real phone

Filled in from a real handset before the finale; until then every cell says so.

| Measure | Result |
|---|---|
| Phone model | pending real phone |
| Android version | pending real phone |
| Cold start to home screen | pending real phone |
| Tap to verdict | pending real phone |
| FFT and features per tap | pending real phone |
| Slope repeatability over 5 readings | pending real phone |
| Crack width error against the test card | pending real phone |
| Hollow-tile kill test ([protocol](docs/kill-test.md)) | runs on the iQOO 16 at the finale |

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
| Housing society | Common areas, many flats | One evidence format across the whole building, and a [dashboard](https://srijamalhar.github.io/thattu/society.html) that finds defects repeated across flats |
| Builder's QA team | Before handover | Catch defects before buyers do |

### Business model

India's seven biggest cities sold [1,00,220 new homes in Q3 2026 alone](https://www.businesstoday.in/real-estate/story/housing-sales-in-top-seven-cities-rise-3-percent-on-year-in-q3-mumbai-records-highest-sales-558274-2026-09-29) (Anarock). Karnataka RERA has issued 2,338 recovery orders, and [only 291 buyers got relief](https://www.deccanherald.com/india/karnataka/bengaluru/rera-orders-rarely-translate-into-relief-homebuyers-left-in-limbo-in-bengaluru-3898170). A human snagging visit costs [Rs 8,000 to Rs 18,000](https://www.snagmash360.in/blogs/home-inspection-cost-guide/). Thattu sells measured, signed proof at handover, when fixing is still cheap.

| Who pays | Price to test | How we reach them |
|---|---|---|
| Homebuyer, one sealed report | Rs 499 | Play Store, home-loan lenders, builder handover kits |
| Tenant, move-in and move-out pair | Rs 199 | Rental platforms, co-living operators |
| Housing society, yearly licence | Rs 4,999 | Society-management apps |
| Builder QA, per unit | Rs 99 | Direct to mid-size builders |
| Lender or insurer, snag-free certificate | Rs 299 | Partnership; free for the buyer |

Everything runs on the phone and the verifier is a static page, so an extra report has **no server cost**: about 70% contribution margin after GST and the store fee. Prices are hypotheses we are testing, not validated. Full page with sources, unit economics and a market-size slider: **[business model](https://srijamalhar.github.io/thattu/business.html)**.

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

<img src="docs/assets/architecture.svg" alt="Thattu architecture: phone sensors feed a pure-Kotlin core; findings are hash-chained and sealed by a hardware key; the RERA loop and a browser verifier enforce them. Each model is tagged CPU today or NPU at the finale." width="100%">

The same flow as a diagram you can edit:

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
| `core/` | Kotlin (JVM) | Acoustics, tap model, slope, vision, evidence chain, timeline, RERA clock. Pure functions, unit-tested |
| `app/` | Kotlin, Jetpack Compose | Sensors on demand, Room storage, Keystore signing, WorkManager reminder, UI |
| `ml/` | Python | Feature mirror, dataset loader, grouped cross-validation, model export |
| `docs/demo/` | JavaScript | The same algorithms in a browser, parity-tested against the Kotlin core |

```
app/    feature/ (tiletest, slopetest, ponding, crackcapture, propertypassport, evidencevault, rera, tenancy, datacollection) · platform/ (audio, camera, sensors, security) · data/ · work/
core/   acoustic/ · model/ · slope/ · vision/ · evidence/ · dataset/ · timeline/ · rera/   + JVM unit tests
ml/     thattu_ml/ (features, onsets, dataset, synth, train) + tests
docs/   live demo · data-collection protocol · finale plan · demo kit · assets
```

---

## 6. The instruments

| Phone part | Becomes | Status |
|---|---|---|
| Microphone | Tap-test instrument | **Implemented** (app + core) |
| Gravity sensor (accelerometer + gyroscope fusion) | Digital level and drain checker | **Implemented** (app + core) |
| Hardware key store | Evidence signer | **Implemented** (app + core) |
| Camera | Crack width in mm against a coin or ruler, graded by BRE Digest 251 | **Implemented** (app + core) |
| Camera | Ponding test: tracks poured water to the drain or a pool | **Implemented** (app + core) |
| Camera + ARCore | Floor-anchored heat-map | Planned: finale |
| Camera + vision model on the NPU | Learned crack and damp segmentation | Planned: finale |
| Mic, speaker + local LLM on the NPU | Voice-guided inspector in Kannada, Hindi, English | Planned: finale |

### 6.1 Tap test: hearing a void under a tile

**Physics.** A tile bonded to its bed gives a short, bright click. A tile over a void rings lower and longer,
like a small drum.

```mermaid
flowchart LR
    A["Mic, 48 kHz mono<br/>UNPROCESSED source"] --> B["Onset detector<br/>2 ms hops · +18 dB over noise<br/>150 ms refractory"]
    B --> C["Tap window<br/>10 ms before · 80 ms after"]
    C --> D["Features<br/>50 ms FFT, 100 Hz–8 kHz"]
    D --> E["z-scores against<br/>≥ 3 solid reference taps"]
    E --> F{"SOLID · UNCERTAIN<br/>HOLLOW · RETAKE"}
```

| Feature | Definition | Hollow tile |
|---|---|---|
| Spectral centroid | Power-weighted mean frequency, 100 Hz–8 kHz | Lower |
| Low-band ratio | Share of power below 1 kHz | Higher |
| Decay | Time for the envelope to fall 20 dB | Longer |
| SNR, clipping | Tap level over the background; any full-scale sample | Gate the reading, not the verdict |

**Calibration first.** Every floor rings differently, so each test starts with at least three taps on a tile the
user knows is solid. The scorer measures how far a new tap drifts from that reference:

$$
p_{\text{hollow}} = \sigma\big(0.8\,(0.9\,z_{\text{decay}} + 0.7\,z_{\text{low}} - 0.6\,z_{\text{centroid}} - 3)\big)
$$

`HOLLOW` at $p \ge 0.7$, `SOLID` at $p \le 0.3$, `UNCERTAIN` in between, and `RETAKE` whenever the capture
itself is poor (low SNR, too quiet or clipped). Noise never turns into a verdict.

**Learned model.** `ml/` trains a standardised logistic regression with **grouped** cross-validation (taps from one
recording never sit in both train and test) and exports it as plain JSON, so the app can evaluate it with the same
arithmetic and no ML runtime. The app loads it from its assets when one is bundled; the explainable scorer above is
the fallback and the baseline it must beat.

### 6.2 Floor slope and drain fall

The phone lies flat; the gravity vector $g = (g_x, g_y, g_z)$ gives the tilt, the fall and the direction water runs:

$$
\theta = \operatorname{atan2}\!\left(\sqrt{g_x^2+g_y^2},\ g_z\right), \qquad
\text{fall} = 1000\cdot\frac{\sqrt{g_x^2+g_y^2}}{g_z}\ \text{mm/m}
$$

**Reversal cancels sensor error.** Every phone's sensor has a small offset. Thattu takes a second reading at the same
spot with the phone turned 180°. Turning flips the true tilt but not the offset, so the difference cancels it:

$$
g_{\text{corrected}} = \left(\tfrac{a_x-b_x}{2},\ \tfrac{a_y-b_y}{2},\ \tfrac{a_z+b_z}{2}\right)
$$

A stability score drops when the phone wobbles or moves, and the drain check returns `DRAINS`, `TOO_FLAT`
(below 10 mm/m by default, configurable to local guidance) or `FALLS_AWAY`.

### 6.3 Crack width and ponding

**Cracks.** A crack is a thin region darker than its surroundings: pixels at least 25 grey levels below their
local mean are kept, and the largest connected region is the crack. The mean is taken over three windows
(31, 95 and 287 px across), so a hairline under uneven light and a wide crack filling the frame are both found whole. A chamfer distance transform
gives the widest point; Zhang–Suen thinning gives the centre line and its length. Two taps on a coin or ruler of
known length set the scale, and the width is graded with the damage categories of BRE Digest 251; category 3
(over 5 mm) and above is flagged for a structural engineer. Confidence falls when the crack is only a pixel or two
wide, which tells the user to move closer.

**Accuracy.** A test renders cracks the way a camera records them (partly dark edge pixels, lens blur, sensor
noise) from 1.5 to 100 px wide at four angles: the widest point is within 1.5 px or 10% of the truth from 3 px
up, and never reads narrower below that. A printable [crack test card](docs/kit/README.md#crack-test-card)
puts five known widths (0.5 to 12 mm) in front of the real camera; rendered at 3, 5 and 10 px per mm, every
one lands in its BRE category. Length is less exact for a crack that is wide for its length, and the category
depends only on width.

**Ponding.** The phone records the dry floor with its crosshair on the drain, then watches a poured mug of water.
Wet tiles read darker than dry ones, after subtracting the frame's median shift so a moving camera is not mistaken
for water. The tracker follows the wet area until it reaches the drain or stops growing and stops moving (a puddle
that keeps its size while it runs is still flowing), and reports where it pooled and which way it flowed.

### 6.4 The RERA clock

The legal process is a state machine, not a reminder:

```mermaid
stateDiagram-v2
    [*] --> AWAITING_REPAIR: notice served within 5 years of possession
    [*] --> OUTSIDE_LIABILITY: reported after 5 years (still documented)
    AWAITING_REPAIR --> FIXED: re-scan is clean
    AWAITING_REPAIR --> RESCAN_DUE: day 30 passes
    RESCAN_DUE --> FIXED: re-scan is clean
    RESCAN_DUE --> ESCALATE: re-scan still finds the defect
    ESCALATE --> [*]: K-RERA complaint drafted
    FIXED --> [*]
```

The notice lists only findings above threshold (hollow probability ≥ 0.7, or a floor that falls away from or is too
flat for its drain) and cites the evidence head hash. A WorkManager job, the only background work in the app,
reminds the user on day 30. The notice can be drafted in English or Kannada; the K-RERA complaint stays in English.
Letters are **drafts**: the user reviews them before sending.

### 6.5 Move-in vs move-out

Tenants scan the flat on the day they move in and again on the day they move out. The app splits the records at the
start of the move-out scan, keeps the latest reading of each spot in each scan, and sorts every defect at move-out
into **new during the tenancy**, **worse than at move-in** (a crack that widened by more than 0.2 mm) or
**pre-existing**. Because both scans sit in the same signed chain, the landlord can check the split for themselves.

---

## 7. Evidence you can verify

### Two confidences, kept apart on purpose

| Confidence | Question | Comes from |
|---|---|---|
| Measurement | Did the phone capture a clean reading? | SNR, level and clipping; sensor stability |
| Defect | How strongly does that reading point to a real defect? | Hollow probability; fall toward the drain |

A loud, clean tap on a solid tile is high measurement, low defect. A faint tap on a hollow tile is low measurement:
Thattu asks for a retake instead of guessing.

### The chain

```mermaid
flowchart LR
    G["genesis<br/>000…000"] --> R1["record 1<br/>prev = genesis"] --> R2["record 2<br/>prev = H(record 1)"] --> RN["record n<br/>prev = H(record n−1)"]
    RN --> S["seal = ECDSA-P256(H(record n))<br/>key in StrongBox or TEE"]
    S --> Q["QR: thattu1 · head · signature · public key"]
```

1. **Record.** Time, room, location, test kind, measurement, method, calibration, both confidences, SHA-256 of every
   photo or audio file, device and app version.
2. **Canonical JSON.** Sorted keys, no whitespace, six-decimal locale-free numbers, so the same record gives the same
   bytes on every device and in every language.
3. **Chain.** Each record carries the hash of the one before it. Records are never edited: a re-scan or repair check
   appends a new record that points back.
4. **Seal.** The chain head is signed with an EC P-256 key generated inside StrongBox (or the TEE where StrongBox is
   absent). The private key never leaves secure hardware, and the hardware's attestation certificates, checked against
   Google's roots, prove it.
5. **QR.** Anyone holding the report scans the QR, recomputes the head from the records and checks the signature.
6. **Report file.** The vault shares one `.thattu.json` file with every record, the seal and the key's attestation
   certificates. The [report verifier](https://srijamalhar.github.io/thattu/verify.html) checks the chain, the seal, the
   hardware key and the clock in any browser, without uploading the file.

### Threat model

| Attack | Caught? | How |
|---|---|---|
| Edit a measurement after sealing | Yes | Hash no longer matches; the first broken link is reported |
| Delete or reorder records | Yes | The `previous_hash` links break |
| Re-sign altered records with another key | Visible | The QR carries the public key; a different key is a different device |
| Claim the seal key lives in secure hardware when it doesn't | Yes | The key is generated with an attestation challenge; its certificate chain must link to a Google attestation root and attest the seal key, and it reports the TEE or StrongBox level and the boot state |
| Fake a defect (stage a hollow sound, tilt the phone) | No | A seal proves integrity, not truth. Confidences, re-scans and an engineer's review carry that |
| Change the phone's clock mid-inspection | Yes | The chain fixes the order of records, so a time earlier than a record before it, or later than now, is flagged at that record |
| Set the clock wrong before the first record | Yes, once checked | **Check the clock** in the vault adds a record comparing the phone's clock with Android's network time (13+) or satellite time (12+), which Settings cannot change; it sits in the sealed chain |

---

## 8. Engineering decisions

| Decision | Why | Trade-off |
|---|---|---|
| Pure-Kotlin `core`, Android only for I/O | Every rule is unit-tested on the JVM in milliseconds | A thin adapter layer in `app` |
| Explainable scorer before a learned model | Works on any floor after 3 calibration taps; the model must beat it to ship | Hand-set weights until real data arrives |
| Logistic regression exported as JSON | Same arithmetic in Kotlin, Python and JS; no runtime on the phone | Less capacity than a neural network; enough for 4 features |
| Grouped cross-validation | Taps from one recording never leak between train and test | Needs many recordings, not many taps |
| `UNPROCESSED` audio source | Noise suppression eats the transients a tap test needs | Falls back to `VOICE_RECOGNITION` on phones without it |
| One algorithm, three languages, parity tests | The demo, the trainer and the app can't silently disagree | Three implementations to keep in step |
| Append-only evidence | History is the evidence; nothing is overwritten | Storage grows with every re-scan |
| Sensors only while a test runs; one background job | Battery and heat stay low, which HackTracker measures | Each test re-opens its sensor |

---

## 9. Verification

| Module | What is tested | Tests |
|---|---|---|
| `core/acoustic` | FFT, spectrum, onset detection, streaming windows at any chunk size, features, scorer; **why bars whose pushes add up to the verdict**; Haptic Hammer spike gate (Cohen's d) | 29 |
| `core/evidence` | Canonical JSON, chain breaks on edit, delete and reorder, seal and QR round trip, clock wound back or set ahead, key attestation chains, report files, time anchors; **3,000 random forgeries, every one caught**; witness co-sign: two independent keys, a removed witness breaks the seal, a changed role or a self-witness is refused | 42 |
| `core/slope` | Tilt, 180° reversal, drain verdicts | 10 |
| `core/rera` | Liability window, 30-day clock, stages, letters list only real defects (tiles, drains, cracks, ponding), Kannada notice | 13 |
| `core/model` | **Python–Kotlin parity:** the exported tap model gives the same probability to 1e-12; JSON reader | 4 |
| `core/vision` | Crack width, length and BRE 251 category; width accuracy across widths, angles and blur; scale references; ponding verdicts and flow; moving water is not a pool; frame rotation; fixed scenes shared with the demo; **same-tile re-scan matching: 9 of 10 re-shots recognised, 0 impostor tiles pass** | 27 |
| `core/dataset` | WAV round trip within one step, recording names, dataset progress, a shared fixture | 5 |
| `core/society` | Worst flats first, repairs drop out, building-wide patterns, tampered reports not counted | 4 |
| `core/inspection` | Room plans (wet rooms get slope and ponding), steps tick off from the chain, older scans and other rooms don't count, worst finding first | 5 |
| `core/explain` | **Fact firewall:** every number, date and hash in model text must trace to a sealed record or the statute; Kannada and Devanagari digits checked too; **1,000 random injected lies, every one caught**; guarded on-device explainer that drops any model answer the firewall rejects, with a rules fallback that passes on 500 random flats | 12 |
| `core/qa` | Builder QA batch: unit status follows the evidence (a repair re-scan clears a defect), 10 units exported to CSV and read back without loss, spreadsheet edits and formula injection handled | 5 |
| `core/report` | One flat report: worst room first, readings in words, seal and how to verify | 5 |
| `core/device` | Built for iQOO 16 readiness: AI path (Gemini Nano, NPU, GPU, CPU), periscope found from focal lengths, per-test verdicts, live tap-analysis speed | 7 |
| `core/perf` | Cost-of-truth ledger: battery drawn, peak temperature, thermal headroom, tap latency percentiles; unsupported readings stay null, charging is not drain | 5 |
| `core/timeline` | Repairs, crack growth, new defects; move-in vs move-out, cracks that widened during a tenancy | 6 |
| `app` | Evidence rows round-trip through Room without changing the hash; every string translated into Kannada and Hindi, no hard-coded on-screen text, language switch and next-step messages | 19 |
| `ml` | Feature physics, onsets, dataset loader, training pipeline, reads a recording saved by the app; crack dataset labeller (budget cap, strict answer parsing, vote reconciliation, licence records), gateway mocked | 62 |
| `docs/demo` | **Parity with Kotlin:** identical tap features, byte-identical canonical JSON, same RERA deadlines, crack and ponding results to 1e-12, report files and key attestation, clock rules, society summary; slope; tamper detection; random-forgery sweep; cost-of-handover calculator; Tikki report explanation and the AI notice polisher with its date-and-head guardrail, and a two-model side-by-side compare (prompt shape, gateway request, fact preservation, per-model error isolation); the guided verifier walkthrough; business model and unit economics; **200 simulated blind boards: 400 of 400 voids found, 6 false alarms in 1,400 solid taps**; witness co-sign checked on a report co-signed in Kotlin | 60 |
| | | **320** |

Every push runs all 320 tests and builds the debug APK on GitHub Actions; the APK from the latest
[build](https://github.com/SrijaMalhar/thattu/actions/workflows/android.yml) can be installed on any Android 10+ phone.

**What the numbers do not show yet.** The training pipeline reaches 99.8% grouped-CV accuracy on **synthetic** taps,
which only proves the pipeline works. Real accuracy will be reported on recordings collected by the
[data-collection protocol](docs/data-collection.md), which the app's **Record taps** screen follows: at least 20 recordings per label across 3+ floor types, plus a
held-out building.

---

## 10. Roadmap

| Phase | Scope | Status |
|---|---|---|
| **Done** (Dec 9 to 20) | Tap, slope, crack, ponding and tenancy instruments; hash-chained evidence sealed by a hardware key with attestation; RERA 30-day clock and notice in Kannada; trusted time; report verifier, a 60-second verifier walkthrough and society dashboard on the web; a licence-tracked, multi-model crack dataset pipeline; the whole app in English, Kannada and Hindi; onboarding and a guided "Inspect a room" flow ending on a room card; why bars on every tap; a battery and heat ledger per inspection; a fact firewall for any model text; a signed release APK from a tag; 320 tests | Shipped |
| **Next** (Dec 21 to 25) | Real tap dataset and a bundled model, Haptic Hammer spike on real tiles, demo video | In progress |
| **Finale** (30 h on the iQOO 16) | Tap model on the NPU via LiteRT, on-device LLM with a fact firewall, voice in 3 languages, ARCore heat map | Planned: [finale plan](docs/finale-plan.md) |

### Finale demo: the jury runs every test

1. **Blind tile board.** Two of nine tiles sit over hidden voids. A juror taps; Thattu maps; we lift the tiles.
2. **Ponding tray.** A tiled tray with a slight dip: slope measured, then poured water tracked to where it pools.
3. **Crack card.** The printed [test card](docs/kit/README.md) with five known widths, then a cracked sample compared against an earlier signed scan.
4. **Tamper test.** A juror edits a sealed record and scans the QR.
5. **Venue floor.** A live tap test on the floor we're standing on.

---

## 11. Privacy and limits

- **Nothing leaves the phone** unless the user shares a report.
- **A screening tool.** Thattu finds likely defects and documents them; serious findings need a qualified engineer.
- **The camera can't see inside walls.** Hidden moisture behind a dry surface still needs a moisture meter.
- **Every floor is different.** Each new floor type starts with calibration taps on a tile known to be solid.

## 12. Run it

**On a phone:** download the APK from the [latest release](https://github.com/SrijaMalhar/thattu/releases/latest) and open it (allow installs from your browser or file manager). Every
[Build run](https://github.com/SrijaMalhar/thattu/actions/workflows/android.yml) also keeps a debug APK for 30 days.

**From source:**

```bash
git clone https://github.com/SrijaMalhar/thattu
cd thattu

./gradlew :core:test                                   # Kotlin core
./gradlew :app:assembleDebug                           # Android app

cd ml && pip install -r requirements.txt && python -m pytest
python -m thattu_ml.train --synthetic 400 --out runs/tap_model.json   # pipeline check
python -m thattu_ml.train --data data/raw                             # real recordings
cd ..

node --test "docs/demo/test/*.test.js"                 # demo + parity tests
python -m http.server --directory docs 8000            # demo at http://localhost:8000
```

---

## Contributors

Thattu is built by a two-person team.

| Contributor | GitHub |
|---|---|
| Srija Malhar | [@SrijaMalhar](https://github.com/SrijaMalhar) |
| Sriya Malhar | [@Sriyamalhar](https://github.com/Sriyamalhar) |

---

<div align="center">
<img src="docs/assets/tikki.svg" width="64" alt="Tikki"><br/>
<sub>Built by <a href="https://github.com/SrijaMalhar">Srija Malhar</a> and <a href="https://github.com/Sriyamalhar">Sriya Malhar</a> · <a href="LICENSE">MIT License</a></sub>
</div>
