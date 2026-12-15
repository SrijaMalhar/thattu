# Thattu

**Your phone becomes a home inspector that hears what's behind your walls.**

*Thattu* means "tap" in Kannada. Thattu turns an ordinary Android phone into an offline home
inspector: it finds defects in a flat, records signed proof, and pushes the builder to fix them
under RERA Section 14(3).

Built for the iQOO Builders Cup: India Edition (Smart Living track).

## The loop: Detect → Prove → Enforce

| Stage | What happens |
| --- | --- |
| Detect | Phone sensors and on-device AI test tiles, floors and walls room by room |
| Prove | Every photo, sound and reading is hashed and signed at capture |
| Enforce | An agent tracks the builder's 30 days, re-scans the repair, and drafts a K-RERA complaint if nothing is fixed |

## What the phone does

| Phone part | Becomes | Output |
| --- | --- | --- |
| Microphone + audio model | Tap-test instrument | Hollow tiles on a live camera heat-map |
| Accelerometer + gyroscope | Digital level | Floor slope and fall toward the drain |
| Camera | Ponding test | Where poured water pools |
| Camera + vision model | Crack and damp inspector | Crack width against a reference |
| Microphone, speaker + local LLM | Voice-guided inspector | Hands-free guidance in Kannada, Hindi or English |
| Hardware-backed key store | Evidence signer | Tamper-evident records and a QR-verifiable report |

## Repository layout

```
app/    Android app (Kotlin, Jetpack Compose)
core/   Pure Kotlin logic: acoustics, slope, evidence, RERA clock (JVM unit tests)
ml/     Python: tap-sound features, data tools and model training
docs/   Design notes and data-collection protocol
```

## Tech stack

- Kotlin, Jetpack Compose, CameraX, ARCore
- LiteRT on the NPU for the tap and crack models
- MediaPipe LLM Inference for the on-device agent
- Android Keystore and C2PA for signed evidence
- Python, NumPy and scikit-learn for model training

## Build

Open the project in Android Studio and run the `app` configuration, or:

```
./gradlew :core:test        # pure Kotlin unit tests
./gradlew :app:assembleDebug
```

Python tooling lives in [`ml/`](ml/README.md).

## Status

Prototype in progress. Thattu screens for defects; serious findings should be checked by a
qualified engineer.
